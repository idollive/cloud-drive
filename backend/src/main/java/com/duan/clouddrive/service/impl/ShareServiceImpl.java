package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.RedisKeys;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.CreateShareRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.ShareAccessLog;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.ShareAccessLogMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.security.RedisFailurePolicy;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.ShareService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.service.ZipItem;
import com.duan.clouddrive.service.ZipSupport;
import com.duan.clouddrive.util.RequestUtils;
import com.duan.clouddrive.vo.ShareDetailVO;
import com.duan.clouddrive.vo.ShareItemVO;
import com.duan.clouddrive.vo.SharePublicVO;
import com.duan.clouddrive.vo.ShareVO;
import com.duan.clouddrive.vo.VerifyResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 分享服务实现（C1/C2/C3）。
 *
 * <p>关键约定：</p>
 * <ul>
 *   <li>提取码只存 BCrypt 哈希，校验通过后签发访问票据（Redis TTL，默认 30 分钟）。</li>
 *   <li>Redis 异常不直接 500：失败计数/限流降级放行（fail-open），票据写入失败降级为 HMAC 签名票据，本地可校验。</li>
 *   <li>跨用户对象一律按“不存在”处理，不泄露存在性。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShareServiceImpl implements ShareService {

    private static final String PERMISSION_PREVIEW = "PREVIEW";
    private static final String PERMISSION_DOWNLOAD = "DOWNLOAD";
    private static final String PERMISSION_UPLOAD = "UPLOAD";
    private static final Set<String> PERMISSIONS = Set.of(PERMISSION_PREVIEW, PERMISSION_DOWNLOAD, PERMISSION_UPLOAD);

    private static final String ACTION_VIEW = "VIEW";
    private static final String ACTION_DOWNLOAD = "DOWNLOAD";
    private static final String ACTION_UPLOAD = "UPLOAD";

    private static final int TARGET_TYPE_FILE = 1;
    private static final int TARGET_TYPE_FOLDER = 2;

    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_CANCELLED = 0;
    private static final int STATUS_EXPIRED = 2;

    /** share_link.share_code 为 CHAR(8) */
    private static final int SHARE_CODE_LENGTH = 8;
    private static final String SHARE_CODE_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int SHARE_CODE_RETRY = 10;

    /** 提取码固定 4 位数字 */
    private static final Pattern EXTRACT_CODE_PATTERN = Pattern.compile("^\\d{4}$");

    /** 公开接口限流：同一 IP 同一行为 60 秒内最多 60 次（brief 未给定阈值，取偏宽松值，主要防脚本暴力尝试） */
    private static final int RATE_WINDOW_SECONDS = 60;
    private static final int RATE_LIMIT_PER_ACTION = 60;

    /** 最近访问日志条数 */
    private static final int RECENT_LOG_LIMIT = 20;

    /** Redis 不可用时的签名票据前缀（s1: HMAC-SHA256 降级票据） */
    private static final String SIGNED_TICKET_PREFIX = "s1.";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ShareLinkMapper shareLinkMapper;
    private final ShareAccessLogMapper shareAccessLogMapper;
    private final FileVersionMapper fileVersionMapper;
    private final FileInfoMapper fileInfoMapper;
    private final FolderMapper folderMapper;
    private final SysUserMapper sysUserMapper;
    private final StorageService storageService;
    private final OperationLogService operationLogService;
    private final StringRedisTemplate redisTemplate;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;
    private final SysConfigService sysConfigService;
    private final RedisFailurePolicy redisFailurePolicy;
    private final UploadPolicy uploadPolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareVO create(CreateShareRequest request) {
        Long userId = SecurityUtils.currentUserId();
        Integer targetType = request.getTargetType();
        if (targetType == null || (targetType != TARGET_TYPE_FILE && targetType != TARGET_TYPE_FOLDER)) {
            throw paramError("分享目标类型不合法");
        }
        String permission = normalizePermission(request.getPermission());
        if (PERMISSION_UPLOAD.equals(permission) && targetType != TARGET_TYPE_FOLDER) {
            // 只有文件夹分享才允许游客投递
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }

        // 目标必须属于当前用户，跨用户按不存在处理
        String fileName;
        Long fileSize;
        if (targetType == TARGET_TYPE_FILE) {
            FileInfo file = fileInfoMapper.selectById(request.getTargetId());
            if (file == null || !userId.equals(file.getUserId())) {
                throw new BusinessException(ResultCode.FILE_NOT_FOUND);
            }
            fileName = file.getName();
            fileSize = file.getSize();
        } else {
            Folder folder = folderMapper.selectById(request.getTargetId());
            if (folder == null || !userId.equals(folder.getUserId())) {
                throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
            }
            fileName = folder.getName();
            fileSize = null;
        }

        LocalDateTime expireTime = resolveExpireTime(request.getExpireDays());
        String extractCodeHash = hashExtractCode(request.getExtractCode());
        int maxDownloads = request.getMaxDownloads() == null ? 0 : request.getMaxDownloads();
        if (maxDownloads < 0) {
            throw paramError("下载次数上限不能为负数");
        }

        ShareLink link = new ShareLink();
        link.setUserId(userId);
        link.setTargetType(targetType);
        link.setTargetId(request.getTargetId());
        link.setShareCode(generateShareCode());
        link.setExtractCode(extractCodeHash);
        link.setPermission(permission);
        link.setExpireTime(expireTime);
        link.setMaxDownloads(maxDownloads);
        link.setDownloadCount(0);
        link.setVisitCount(0);
        link.setStatus(STATUS_ACTIVE);
        LocalDateTime now = LocalDateTime.now();
        link.setCreateTime(now);
        link.setUpdateTime(now);
        shareLinkMapper.insert(link);
        operationLogService.record(userId, "share", "create", "share", link.getId(), "创建分享:" + link.getShareCode());
        return toVO(link, fileName, fileSize);
    }

    @Override
    public PageResult<ShareVO> list(int page, int size) {
        Long userId = SecurityUtils.currentUserId();
        long current = Math.max(page, 1);
        long pageSize = size < 1 ? 10 : Math.min(size, 100);
        IPage<ShareLink> result = shareLinkMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<ShareLink>lambdaQuery()
                        .eq(ShareLink::getUserId, userId)
                        .orderByDesc(ShareLink::getCreateTime)
                        .orderByDesc(ShareLink::getId));
        List<ShareLink> links = result.getRecords();
        Map<Long, FileInfo> files = loadTargetFiles(links);
        Map<Long, Folder> folders = loadTargetFolders(links);
        List<ShareVO> records = new ArrayList<>(links.size());
        for (ShareLink link : links) {
            if (isFileTarget(link)) {
                FileInfo file = files.get(link.getTargetId());
                records.add(toVO(link, file == null ? null : file.getName(), file == null ? null : file.getSize()));
            } else {
                Folder folder = folders.get(link.getTargetId());
                records.add(toVO(link, folder == null ? null : folder.getName(), null));
            }
        }
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public ShareDetailVO detail(Long id) {
        ShareLink link = requireOwnShare(id);
        TargetInfo target = resolveTargetInfo(link);
        List<ShareAccessLog> logs = shareAccessLogMapper.selectList(Wrappers.<ShareAccessLog>lambdaQuery()
                .eq(ShareAccessLog::getShareId, link.getId())
                .orderByDesc(ShareAccessLog::getCreateTime)
                .orderByDesc(ShareAccessLog::getId)
                .last("LIMIT " + RECENT_LOG_LIMIT));
        List<ShareDetailVO.AccessLogItem> recentLogs = new ArrayList<>(logs.size());
        for (ShareAccessLog logEntity : logs) {
            recentLogs.add(ShareDetailVO.AccessLogItem.from(logEntity));
        }
        return ShareDetailVO.from(toVO(link, target.fileName(), target.fileSize()), recentLogs);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        Long userId = SecurityUtils.currentUserId();
        ShareLink link = requireOwnShare(id);
        if (Objects.equals(link.getStatus(), STATUS_CANCELLED)) {
            return;
        }
        shareLinkMapper.update(null, Wrappers.<ShareLink>lambdaUpdate()
                .eq(ShareLink::getId, id)
                .eq(ShareLink::getUserId, userId)
                .set(ShareLink::getStatus, STATUS_CANCELLED)
                .set(ShareLink::getUpdateTime, LocalDateTime.now()));
        operationLogService.record(userId, "share", "cancel", "share", id, "取消分享:" + link.getShareCode());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long userId = SecurityUtils.currentUserId();
        ShareLink link = requireOwnShare(id);
        if (!isDeletableShare(link)) {
            // 仅已取消（0）与已过期（2，含 expireTime 已过）的分享允许删除，有效分享须先取消
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        shareLinkMapper.softDelete(id, userId);
        operationLogService.record(userId, "share", "delete", "share", id, "删除分享到回收站:" + link.getShareCode());
    }

    @Override
    public SharePublicVO publicMeta(String code, String accessToken) {
        ShareLink link = requireActiveShare(code);
        checkRate("view");
        // 访问次数 +1：直接用 SQL 自增，避免并发覆盖
        shareLinkMapper.increaseVisitCount(link.getId());
        TargetInfo target = resolveTargetInfo(link);
        if (target.fileName() == null) {
            // 分享目标已被删除/移入回收站，按分享不存在处理
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        SysUser owner = sysUserMapper.selectById(link.getUserId());
        String nickname = null;
        if (owner != null) {
            nickname = StringUtils.hasText(owner.getNickname()) ? owner.getNickname() : owner.getUsername();
        }
        recordAccessLog(link.getId(), ACTION_VIEW, 1, null);
        if (StringUtils.hasText(link.getExtractCode())) {
            if (!StringUtils.hasText(accessToken)) {
                return SharePublicVO.restricted(nickname);
            }
            validateTicket(link, accessToken);
        }
        return SharePublicVO.from(link, target.fileName(), target.fileSize(), nickname);
    }

    @Override
    public List<ShareItemVO> items(String code, String accessToken) {
        ShareLink link = requireActiveShare(code);
        checkRate("items");
        if (!isFolderTarget(link)) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        validateTicketIfNeeded(link, accessToken);
        List<ShareItemVO> result = new ArrayList<>();
        // 文件夹在前、文件在后，各自按创建时间倒序
        List<Folder> folders = folderMapper.selectList(Wrappers.<Folder>lambdaQuery()
                .eq(Folder::getUserId, link.getUserId())
                .eq(Folder::getParentId, link.getTargetId())
                .orderByDesc(Folder::getCreateTime)
                .orderByDesc(Folder::getId));
        for (Folder folder : folders) {
            result.add(ShareItemVO.ofFolder(folder));
        }
        List<FileInfo> files = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, link.getUserId())
                .eq(FileInfo::getFolderId, link.getTargetId())
                .orderByDesc(FileInfo::getCreateTime)
                .orderByDesc(FileInfo::getId));
        for (FileInfo file : files) {
            result.add(ShareItemVO.ofFile(file));
        }
        return result;
    }

    @Override
    public VerifyResultVO verify(String code, String extractCode) {
        ShareLink link = requireActiveShare(code);
        checkRate("verify");
        String ip = RequestUtils.currentClientIp();
        if (isVerifyLocked(link.getShareCode(), ip)) {
            throw new BusinessException(ResultCode.EXTRACT_CODE_LOCKED);
        }
        int ttlSeconds = Math.max(appProperties.getShare().getTicketTtlMinutes(), 1) * 60;
        // 无提取码分享：直接签发票据，便于前端统一携带 accessToken
        if (!StringUtils.hasText(link.getExtractCode())) {
            String token = issueTicket(link, ttlSeconds);
            recordAccessLog(link.getId(), ACTION_VIEW, 1, "verify");
            return VerifyResultVO.of(token, ttlSeconds);
        }
        boolean matched = StringUtils.hasText(extractCode)
                && passwordEncoder.matches(extractCode.trim(), link.getExtractCode());
        if (!matched) {
            long fails = increaseVerifyFail(link.getShareCode(), ip);
            recordAccessLog(link.getId(), ACTION_VIEW, 0, "verify-fail");
            int limit = appProperties.getShare().getVerifyFailLimit();
            if (fails > limit) {
                lockVerify(link.getShareCode(), ip);
                throw new BusinessException(ResultCode.EXTRACT_CODE_LOCKED);
            }
            throw new BusinessException(ResultCode.EXTRACT_CODE_ERROR);
        }
        clearVerifyFail(link.getShareCode(), ip);
        String token = issueTicket(link, ttlSeconds);
        recordAccessLog(link.getId(), ACTION_VIEW, 1, "verify");
        return VerifyResultVO.of(token, ttlSeconds);
    }

    @Override
    public String previewUrl(String code, String accessToken, Long fileId) {
        ShareLink link = requireActiveShare(code);
        checkRate("preview");
        // 阶段 C 审查修复：UPLOAD（投递箱）分享只允许上传，不提供在线预览，避免绕过下载权限
        if (PERMISSION_UPLOAD.equals(link.getPermission())) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        validateTicketIfNeeded(link, accessToken);
        checkReferer();
        FileInfo file = resolveShareFile(link, fileId);
        // 预览使用 inline，浏览器直接展示而不是触发下载
        return storageService.presignInlineUrl(file.getObjectKey(), presignDuration(), file.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String downloadUrl(String code, String accessToken, Long fileId) {
        ShareLink link = requireActiveShare(code);
        checkRate("download");
        if (!PERMISSION_DOWNLOAD.equals(link.getPermission())) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        validateTicketIfNeeded(link, accessToken);
        checkReferer();
        FileInfo file = resolveShareFile(link, fileId);
        // 先成功生成签名 URL，再占用下载次数；签名失败不消耗额度。
        String url = storageService.presignGetUrl(file.getObjectKey(), presignDuration(), file.getName());
        if (shareLinkMapper.increaseDownloadCountWithinLimit(link.getId()) == 0) {
            throw new BusinessException(ResultCode.DOWNLOAD_LIMIT_EXCEEDED);
        }
        recordAccessLog(link.getId(), ACTION_DOWNLOAD, 1, file.getName());
        operationLogService.record(link.getUserId(), "share", "download", "share", link.getId(),
                "分享下载:" + file.getName());
        return url;
    }

    @Override
    public void folderZip(String code, String accessToken, OutputStream outputStream) {
        ShareLink link = requireActiveShare(code);
        checkRate("zip");
        // 仅文件夹分享且非 UPLOAD 投递箱允许打包下载
        if (!isFolderTarget(link) || PERMISSION_UPLOAD.equals(link.getPermission())) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        validateTicketIfNeeded(link, accessToken);
        checkReferer();
        Folder root = folderMapper.selectById(link.getTargetId());
        if (root == null || !link.getUserId().equals(root.getUserId())) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        List<Folder> folders = folderMapper.selectAnyByPathPrefix(link.getUserId(), root.getPath());
        Map<Long, String> relative = ZipSupport.relativePaths(root, folders);
        List<FileInfo> files = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, link.getUserId())
                .in(FileInfo::getFolderId, relative.keySet()));
        List<ZipItem> items = new ArrayList<>(files.size());
        for (FileInfo file : files) {
            String sub = relative.getOrDefault(file.getFolderId(), "");
            String path = sub.isEmpty()
                    ? root.getName() + "/" + file.getName()
                    : root.getName() + "/" + sub + "/" + file.getName();
            items.add(new ZipItem(path, file.getObjectKey()));
        }
        if (shareLinkMapper.increaseDownloadCountWithinLimit(link.getId()) == 0) {
            throw new BusinessException(ResultCode.DOWNLOAD_LIMIT_EXCEEDED);
        }
        recordAccessLog(link.getId(), ACTION_DOWNLOAD, 1, "folder:" + root.getName());
        operationLogService.record(link.getUserId(), "share", "zip", "share", link.getId(),
                "分享文件夹打包下载:" + root.getName());
        ZipSupport.write(items, storageService, outputStream);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareItemVO guestUpload(String code, String accessToken, MultipartFile file) {
        ShareLink link = requireActiveShare(code);
        checkRate("upload");
        if (!PERMISSION_UPLOAD.equals(link.getPermission())) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        validateTicketIfNeeded(link, accessToken);
        // 目标文件夹必须仍存在且属于分享者（分享后目录可能被删除）
        Folder targetFolder = folderMapper.selectById(link.getTargetId());
        if (targetFolder == null || !link.getUserId().equals(targetFolder.getUserId())) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        if (file == null || file.isEmpty()) {
            throw paramError("上传文件不能为空");
        }
        long size = file.getSize();
        if (size > sysConfigService.maxFileSize()) {
            throw new BusinessException(ResultCode.FILE_TOO_LARGE);
        }
        String name = resolveUploadName(file.getOriginalFilename());
        uploadPolicy.validate(name, file.getContentType());
        String sha256;
        try (InputStream source = file.getInputStream()) {
            sha256 = sha256Hex(source);
        } catch (IOException e) {
            log.warn("流式读取游客上传文件摘要失败: {}", e.getMessage());
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "读取上传文件失败");
        }
        String objectKey = objectKeyOf(sha256);
        // 与 UploadServiceImpl 一致：同目录同名不允许（即便内容相同也按同名处理）
        ensureNameAvailable(link.getUserId(), link.getTargetId(), name);

        Long ownerId = link.getUserId();
        SysUser owner = sysUserMapper.selectById(ownerId);
        if (owner == null) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        long used = owner.getUsedBytes() == null ? 0L : owner.getUsedBytes();
        long quota = owner.getQuotaBytes() == null ? 0L : owner.getQuotaBytes();
        if (used + size > quota) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }

        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : mimeOf(name);
        String tempKey = "tmp/guest/" + java.util.UUID.randomUUID();
        try {
            if (!storageService.exists(objectKey)) {
                // multipart 流不整读入 JVM：先写临时对象，再流式复制到内容寻址正式键。
                try (InputStream source = file.getInputStream()) {
                    storageService.putObject(tempKey, source, size, contentType);
                }
                storageService.copyObject(tempKey, objectKey, size, contentType);
            }
        } catch (IOException e) {
            log.warn("流式写入游客上传文件失败: {}", e.getMessage());
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "读取上传文件失败");
        } finally {
            safeDeleteTempObject(tempKey);
        }

        FileInfo info = new FileInfo();
        info.setUserId(ownerId);
        info.setFolderId(link.getTargetId());
        info.setName(name);
        info.setExt(extOf(name));
        info.setSize(size);
        info.setSha256(sha256);
        info.setObjectKey(objectKey);
        info.setMimeType(contentType);
        info.setCurrentVersion(1);
        LocalDateTime now = LocalDateTime.now();
        info.setCreateTime(now);
        info.setUpdateTime(now);
        fileInfoMapper.insert(info);
        // 与普通上传保持一致：写入 v1 版本快照，保证版本历史完整（C3/C4 一致性）
        insertInitialVersion(info);
        // 条件扣减配额：并发下可能被其它上传挤占，返回 0 表示配额不足（事务回滚已插入的记录）
        if (sysUserMapper.increaseUsedBytesWithinQuota(ownerId, size) == 0) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
        recordAccessLog(link.getId(), ACTION_UPLOAD, 1, name);
        operationLogService.record(ownerId, "share", "upload", "file", info.getId(), "游客上传:" + name);
        return ShareItemVO.ofFile(info);
    }

    // ------------------------------------------------------------------
    // 内部方法
    // ------------------------------------------------------------------

    private boolean isFileTarget(ShareLink link) {
        return Objects.equals(link.getTargetType(), TARGET_TYPE_FILE);
    }

    private boolean isFolderTarget(ShareLink link) {
        return Objects.equals(link.getTargetType(), TARGET_TYPE_FOLDER);
    }

    private ShareVO toVO(ShareLink link, String fileName, Long fileSize) {
        return ShareVO.from(link, fileName, fileSize, shareUrl(link.getShareCode()));
    }

    private String shareUrl(String shareCode) {
        return appProperties.getShare().getPublicBaseUrl() + shareCode;
    }

    private Map<Long, FileInfo> loadTargetFiles(List<ShareLink> links) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ShareLink link : links) {
            if (isFileTarget(link) && link.getTargetId() != null) {
                ids.add(link.getTargetId());
            }
        }
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, FileInfo> map = new HashMap<>();
        for (FileInfo file : fileInfoMapper.selectByIds(ids)) {
            map.put(file.getId(), file);
        }
        return map;
    }

    private Map<Long, Folder> loadTargetFolders(List<ShareLink> links) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ShareLink link : links) {
            if (isFolderTarget(link) && link.getTargetId() != null) {
                ids.add(link.getTargetId());
            }
        }
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Folder> map = new HashMap<>();
        for (Folder folder : folderMapper.selectBatchIds(ids)) {
            map.put(folder.getId(), folder);
        }
        return map;
    }

    /** 分享目标名称/大小，目标不存在时 fileName 为 null。 */
    private TargetInfo resolveTargetInfo(ShareLink link) {
        if (isFileTarget(link)) {
            FileInfo file = fileInfoMapper.selectById(link.getTargetId());
            return new TargetInfo(file == null ? null : file.getName(), file == null ? null : file.getSize());
        }
        Folder folder = folderMapper.selectById(link.getTargetId());
        return new TargetInfo(folder == null ? null : folder.getName(), null);
    }

    private ShareLink requireOwnShare(Long id) {
        Long userId = SecurityUtils.currentUserId();
        ShareLink link = shareLinkMapper.selectById(id);
        // 跨用户/不存在一律 40001，不泄露存在性
        if (link == null || !userId.equals(link.getUserId())) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        return link;
    }

    /** 分享是否可删除进回收站：已取消，或已过期（status=2 或 expireTime 已过）。 */
    private boolean isDeletableShare(ShareLink link) {
        if (Objects.equals(link.getStatus(), STATUS_CANCELLED) || Objects.equals(link.getStatus(), STATUS_EXPIRED)) {
            return true;
        }
        return Objects.equals(link.getStatus(), STATUS_ACTIVE)
                && link.getExpireTime() != null
                && !link.getExpireTime().isAfter(LocalDateTime.now());
    }

    /** 公开访问前置校验：存在且有效、未过期。 */
    private ShareLink requireActiveShare(String shareCode) {
        if (!StringUtils.hasText(shareCode)) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        ShareLink link = shareLinkMapper.selectByCode(shareCode.trim());
        if (link == null) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        if (!Objects.equals(link.getStatus(), STATUS_ACTIVE)) {
            // 已取消（0）与已过期（2）统一按 40003 处理
            throw new BusinessException(ResultCode.SHARE_EXPIRED);
        }
        if (link.getExpireTime() != null && !link.getExpireTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException(ResultCode.SHARE_EXPIRED);
        }
        return link;
    }

    /**
     * 解析分享对应的文件。
     *
     * <p>文件分享直接取 targetId；文件夹分享必须提供 fileId，且文件必须属于分享者且位于目标文件夹，
     * 防止通过任意 fileId 越权读取他人文件。</p>
     */
    private FileInfo resolveShareFile(ShareLink link, Long fileId) {
        if (isFileTarget(link)) {
            FileInfo file = fileInfoMapper.selectById(link.getTargetId());
            if (file == null || !link.getUserId().equals(file.getUserId())) {
                throw new BusinessException(ResultCode.FILE_NOT_FOUND);
            }
            return file;
        }
        if (fileId == null) {
            throw paramError("文件夹分享必须指定 fileId");
        }
        FileInfo file = fileInfoMapper.selectById(fileId);
        if (file == null || !link.getUserId().equals(file.getUserId())
                || !link.getTargetId().equals(file.getFolderId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        return file;
    }

    private String normalizePermission(String permission) {
        if (!StringUtils.hasText(permission)) {
            throw paramError("分享权限不能为空");
        }
        String value = permission.trim().toUpperCase();
        if (!PERMISSIONS.contains(value)) {
            throw paramError("分享权限不合法");
        }
        return value;
    }

    private LocalDateTime resolveExpireTime(Integer expireDays) {
        if (expireDays == null) {
            return null;
        }
        int maxExpireDays = appProperties.getShare().getMaxExpireDays();
        if (expireDays <= 0 || (maxExpireDays > 0 && expireDays > maxExpireDays)) {
            throw paramError("分享有效期不合法");
        }
        return LocalDateTime.now().plusDays(expireDays);
    }

    private String hashExtractCode(String extractCode) {
        if (!StringUtils.hasText(extractCode)) {
            return null;
        }
        String code = extractCode.trim();
        if (!EXTRACT_CODE_PATTERN.matcher(code).matches()) {
            throw paramError("提取码必须为 4 位数字");
        }
        return passwordEncoder.encode(code);
    }

    private String generateShareCode() {
        for (int i = 0; i < SHARE_CODE_RETRY; i++) {
            StringBuilder builder = new StringBuilder(SHARE_CODE_LENGTH);
            for (int j = 0; j < SHARE_CODE_LENGTH; j++) {
                builder.append(SHARE_CODE_CHARS.charAt(SECURE_RANDOM.nextInt(SHARE_CODE_CHARS.length())));
            }
            String code = builder.toString();
            Long count = shareLinkMapper.selectCount(Wrappers.<ShareLink>lambdaQuery()
                    .eq(ShareLink::getShareCode, code));
            if (count == null || count == 0) {
                return code;
            }
        }
        throw new BusinessException(ResultCode.SYSTEM_ERROR, "生成分享码失败，请重试");
    }

    // ------------------------------------------------------------------
    // 票据：优先 Redis，Redis 不可用时降级为 HMAC 签名票据（C2）
    // ------------------------------------------------------------------

    private String issueTicket(ShareLink link, int ttlSeconds) {
        String token = java.util.UUID.randomUUID().toString().replace("-", "");
        String value = link.getId() + ":" + link.getPermission();
        try {
            redisTemplate.opsForValue().set(RedisKeys.SHARE_TICKET + token, value, Duration.ofSeconds(ttlSeconds));
            return token;
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("share-ticket-write", e, null);
            return signTicket(link, ttlSeconds);
        }
    }

    private void validateTicketIfNeeded(ShareLink link, String accessToken) {
        // 无提取码的分享免票据
        if (!StringUtils.hasText(link.getExtractCode())) {
            return;
        }
        validateTicket(link, accessToken);
    }

    private void validateTicket(ShareLink link, String accessToken) {
        if (!StringUtils.hasText(accessToken)) {
            throw new BusinessException(ResultCode.EXTRACT_CODE_ERROR, "缺少访问凭证，请先校验提取码");
        }
        String token = accessToken.trim();
        String ticketValue = null;
        boolean redisAvailable = true;
        try {
            ticketValue = redisTemplate.opsForValue().get(RedisKeys.SHARE_TICKET + token);
        } catch (RuntimeException e) {
            redisAvailable = false;
            redisFailurePolicy.handle("share-ticket-read", e, null);
        }
        if (ticketValue != null) {
            Long ticketShareId = parseTicketShareId(ticketValue);
            if (!link.getId().equals(ticketShareId)) {
                throw ticketInvalid();
            }
            return;
        }
        if (token.startsWith(SIGNED_TICKET_PREFIX) && verifySignedTicket(link.getId(), token)) {
            return;
        }
        if (!redisAvailable) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "访问凭证校验暂时不可用，请稍后重试");
        }
        throw ticketInvalid();
    }

    private Long parseTicketShareId(String ticketValue) {
        int separator = ticketValue.indexOf(':');
        if (separator <= 0) {
            return null;
        }
        try {
            return Long.parseLong(ticketValue.substring(0, separator));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BusinessException ticketInvalid() {
        return new BusinessException(ResultCode.EXTRACT_CODE_ERROR, "访问凭证无效或已过期，请重新校验提取码");
    }

    private String signTicket(ShareLink link, int ttlSeconds) {
        long expireAt = System.currentTimeMillis() / 1000 + ttlSeconds;
        String payload = link.getId() + ":" + link.getPermission() + ":" + expireAt;
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String encodedPayload = encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = encoder.encodeToString(hmac(encodedPayload));
        return SIGNED_TICKET_PREFIX + encodedPayload + "." + signature;
    }

    private boolean verifySignedTicket(Long expectedShareId, String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return false;
            }
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] signature = decoder.decode(parts[2]);
            if (!MessageDigest.isEqual(hmac(parts[1]), signature)) {
                return false;
            }
            String payload = new String(decoder.decode(parts[1]), StandardCharsets.UTF_8);
            String[] fields = payload.split(":");
            if (fields.length != 3) {
                return false;
            }
            long expireAt = Long.parseLong(fields[2]);
            // 留一点时钟误差余量（60 秒）
            if (expireAt * 1000L + 60_000L <= System.currentTimeMillis()) {
                return false;
            }
            return expectedShareId.equals(Long.parseLong(fields[0]));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private byte[] hmac(String data) {
        String secret = appProperties.getJwt().getSecret();
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("app.jwt.secret 未配置，无法签发降级票据");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC 签名失败", e);
        }
    }

    // ------------------------------------------------------------------
    // 提取码失败计数 / 锁定 / 限流（Redis 异常时降级，不返回 5xx）
    // ------------------------------------------------------------------

    private boolean isVerifyLocked(String shareCode, String ip) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.SHARE_VERIFY_LOCK + shareCode + ":" + ip));
        } catch (RuntimeException e) {
            return redisFailurePolicy.handle("share-verify-lock-read", e, false);
        }
    }

    private long increaseVerifyFail(String shareCode, String ip) {
        String key = RedisKeys.SHARE_VERIFY_FAIL + shareCode + ":" + ip;
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(Math.max(appProperties.getShare().getVerifyWindowMinutes(), 1)));
            }
            return count == null ? 0L : count;
        } catch (RuntimeException e) {
            return redisFailurePolicy.handle("share-verify-fail-increment", e, 0L);
        }
    }

    private void lockVerify(String shareCode, String ip) {
        String key = RedisKeys.SHARE_VERIFY_LOCK + shareCode + ":" + ip;
        try {
            redisTemplate.opsForValue().set(key, "1",
                    Duration.ofMinutes(Math.max(appProperties.getShare().getLockMinutes(), 1)));
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("share-verify-lock-write", e, null);
        }
    }

    private void clearVerifyFail(String shareCode, String ip) {
        try {
            redisTemplate.delete(RedisKeys.SHARE_VERIFY_FAIL + shareCode + ":" + ip);
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("share-verify-fail-clear", e, null);
        }
    }

    private void checkRate(String action) {
        String key = RedisKeys.SHARE_RATE + action + ":" + RequestUtils.currentClientIp();
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofSeconds(RATE_WINDOW_SECONDS));
            }
            if (count != null && count > RATE_LIMIT_PER_ACTION) {
                throw new BusinessException(ResultCode.RATE_LIMITED);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("share-rate-" + action, e, null);
        }
    }

    // ------------------------------------------------------------------
    // 访问日志与上传辅助
    // ------------------------------------------------------------------

    /** 签名 URL 有效期统一取 app.storage.presign-seconds（docs/03 §10）。 */
    private Duration presignDuration() {
        return Duration.ofSeconds(Math.max(appProperties.getStorage().getPresignSeconds(), 1));
    }

    /**
     * 防盗链校验（FR-04-09）：app.share.referer-whitelist 非空时，带 Referer 的请求必须命中白名单，
     * 空 Referer（直接访问/书签）放行，避免破坏正常使用。
     */
    private void checkReferer() {
        List<String> whitelist = appProperties.getShare().getRefererWhitelist();
        if (whitelist == null || whitelist.isEmpty()) {
            return;
        }
        jakarta.servlet.http.HttpServletRequest request = RequestUtils.currentRequest();
        String referer = request == null ? null : request.getHeader("Referer");
        if (!StringUtils.hasText(referer)) {
            return;
        }
        String host;
        try {
            host = new java.net.URI(referer.trim()).getHost();
        } catch (Exception e) {
            host = null;
        }
        if (!StringUtils.hasText(host)) {
            throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
        }
        String lowerHost = host.toLowerCase();
        for (String allowed : whitelist) {
            if (!StringUtils.hasText(allowed)) {
                continue;
            }
            String candidate = allowed.trim().toLowerCase();
            if (lowerHost.equals(candidate) || lowerHost.endsWith("." + candidate)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.SHARE_PERMISSION_DENIED);
    }

    /** 游客上传成功后写入 v1 版本快照。 */
    private void insertInitialVersion(FileInfo info) {
        FileVersion version = new FileVersion();
        version.setFileId(info.getId());
        version.setVersionNo(1);
        version.setObjectKey(info.getObjectKey());
        version.setSize(info.getSize());
        version.setSha256(info.getSha256());
        version.setRemark("初始版本");
        version.setCreateTime(LocalDateTime.now());
        fileVersionMapper.insert(version);
    }

    /** 访问日志 IP 脱敏（FR-04-06）：IPv4 保留前三段，IPv6 保留前四组，其余掩码。 */
    static String maskIp(String ip) {
        if (!StringUtils.hasText(ip)) {
            return "unknown";
        }
        String value = ip.trim();
        if (value.contains(":")) {
            String[] groups = value.split(":");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < groups.length && i < 4; i++) {
                if (i > 0) {
                    sb.append(':');
                }
                sb.append(groups[i]);
            }
            return sb + ":****";
        }
        String[] parts = value.split("\\.");
        if (parts.length == 4) {
            return parts[0] + "." + parts[1] + "." + parts[2] + ".*";
        }
        return "****";
    }

    private void recordAccessLog(Long shareId, String action, int success, String detail) {
        try {
            ShareAccessLog logEntity = new ShareAccessLog();
            logEntity.setShareId(shareId);
            logEntity.setVisitorIp(maskIp(RequestUtils.currentClientIp()));
            logEntity.setUserAgent(truncate(RequestUtils.currentUserAgent(), 255));
            logEntity.setAction(action);
            logEntity.setSuccess(success);
            logEntity.setDetail(truncate(detail, 255));
            logEntity.setCreateTime(LocalDateTime.now());
            shareAccessLogMapper.insert(logEntity);
        } catch (Exception e) {
            log.warn("分享访问日志写入失败: {}", e.getMessage());
        }
    }

    private String resolveUploadName(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            throw paramError("文件名不能为空");
        }
        // 去掉浏览器可能带上的路径部分，防止路径穿越
        String name = originalFilename.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            throw paramError("文件名不能为空");
        }
        if (name.length() > 255) {
            throw paramError("文件名不能超过 255 个字符");
        }
        return name;
    }

    private void ensureNameAvailable(Long userId, Long folderId, String name) {
        Long count = fileInfoMapper.selectCount(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folderId)
                .eq(FileInfo::getName, name));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.FILE_NAME_EXISTS);
        }
    }

    private static String sha256Hex(InputStream source) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (DigestInputStream input = new DigestInputStream(source, digest)) {
                byte[] buffer = new byte[8192];
                while (input.read(buffer) >= 0) {
                    // 只使用固定 8KB 缓冲区，避免游客投递整文件进入 JVM 堆。
                }
                return HexFormat.of().formatHex(digest.digest());
            }
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "计算文件哈希失败");
        }
    }

    private void safeDeleteTempObject(String key) {
        try {
            storageService.delete(key);
        } catch (RuntimeException e) {
            // 清理失败只保留给每日 GC，不能覆盖投递主流程结果。
            log.warn("游客投递临时对象清理失败，等待 GC 补偿: key={}, cause={}", key, e.getMessage());
        }
    }

    /** 与 UploadServiceImpl 保持一致：内容寻址 objectKey = sha[0:2]/sha[2:4]/sha */
    private static String objectKeyOf(String sha256) {
        return sha256.substring(0, 2) + "/" + sha256.substring(2, 4) + "/" + sha256;
    }

    private static String mimeOf(String name) {
        String mime = URLConnection.guessContentTypeFromName(name);
        return StringUtils.hasText(mime) ? mime : "application/octet-stream";
    }

    private static String extOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            return name.substring(dot + 1).toLowerCase();
        }
        return null;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static BusinessException paramError(String message) {
        return new BusinessException(ResultCode.PARAM_ERROR, message);
    }

    /** 分享目标信息（文件大小仅文件分享有值）。 */
    private record TargetInfo(String fileName, Long fileSize) {
    }
}
