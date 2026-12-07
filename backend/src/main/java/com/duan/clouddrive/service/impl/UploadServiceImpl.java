package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.UploadCheckRequest;
import com.duan.clouddrive.dto.UploadInitRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.entity.UploadChunk;
import com.duan.clouddrive.entity.UploadTask;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.UploadChunkMapper;
import com.duan.clouddrive.mapper.UploadTaskMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.StorageGcService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.service.UploadService;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.UploadCheckVO;
import com.duan.clouddrive.vo.UploadInitVO;
import com.duan.clouddrive.vo.UploadStatusVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UploadServiceImpl implements UploadService {

    private static final int MIN_CHUNK_SIZE = 262144;

    /** 每个文件保留的版本记录条数上限（含当前版本）。 */
    private static final int MAX_VERSION_ROWS = 10;

    /** 在线创建文件支持的产品类型（可在线编辑的文本格式，需同时在上传白名单内）。 */
    private static final Set<String> CREATE_ALLOWED_EXTENSIONS = Set.of("md", "txt", "csv");

    private final FileInfoMapper fileInfoMapper;
    private final FileVersionMapper fileVersionMapper;
    private final FolderMapper folderMapper;
    private final SysUserMapper sysUserMapper;
    private final UploadTaskMapper uploadTaskMapper;
    private final SysConfigService sysConfigService;
    private final UploadChunkMapper uploadChunkMapper;
    private final StorageService storageService;
    private final OperationLogService operationLogService;
    private final AppProperties appProperties;
    private final StorageGcService storageGcService;
    private final UploadPolicy uploadPolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UploadCheckVO check(UploadCheckRequest request) {
        Long userId = SecurityUtils.currentUserId();
        uploadPolicy.validate(request.getName(), null);
        String sha = request.getSha256().toLowerCase();
        long folderId = request.getFolderId() == null ? 0L : request.getFolderId();
        checkFolder(userId, folderId);
        FileInfo source = findSource(userId, sha, request.getSize());
        if (source == null) {
            return new UploadCheckVO(false, null, null);
        }
        ensureNameAvailable(userId, folderId, request.getName(), null);
        SysUser user = requireUser(userId);
        ensureQuota(user, request.getSize());
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(folderId);
        file.setName(request.getName());
        file.setExt(extOf(request.getName()));
        file.setSize(request.getSize());
        file.setSha256(sha);
        file.setObjectKey(source.getObjectKey());
        file.setMimeType(mimeOf(request.getName()));
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        if (sysUserMapper.increaseUsedBytesWithinQuota(userId, request.getSize()) == 0) {
            // 并发秒传可能在前置检查后被别的请求占满配额，此处以条件更新兜底并回滚。
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
        operationLogService.record(userId, "file", "fast-upload", "file", file.getId(),
                "秒传文件:" + request.getName());
        return new UploadCheckVO(true, file.getId(), file.getObjectKey());
    }

    @Override
    public UploadInitVO init(UploadInitRequest request) {
        Long userId = SecurityUtils.currentUserId();
        uploadPolicy.validate(request.getFileName(), null);
        SysUser user = requireUser(userId);
        // 阶段 C 审查修复：管理端 sys_config.max_file_size 真正生效
        if (request.getFileSize() > sysConfigService.maxFileSize()) {
            throw new BusinessException(ResultCode.FILE_TOO_LARGE);
        }
        long folderId = request.getFolderId() == null ? 0L : request.getFolderId();
        checkFolder(userId, folderId);
        if (request.getFileId() != null) {
            // 覆盖上传：提前校验目标文件属主，并按大小差值预检配额（合并时会再次兜底）
            FileInfo target = requireOwnedFile(userId, request.getFileId());
            long oldSize = target.getSize() == null ? 0L : target.getSize();
            if (request.getFileSize() > oldSize) {
                ensureQuota(user, request.getFileSize() - oldSize);
            }
        } else {
            ensureQuota(user, request.getFileSize());
        }
        int chunkSize = normalizeChunkSize(request.getChunkSize() == null ? 0 : request.getChunkSize());
        int totalChunks = (int) ((request.getFileSize() + chunkSize - 1) / chunkSize);
        LocalDateTime now = LocalDateTime.now();
        UploadTask task = new UploadTask();
        task.setUploadId(UUID.randomUUID().toString());
        task.setUserId(userId);
        task.setFileName(request.getFileName());
        task.setFileSha256(request.getSha256().toLowerCase());
        task.setFileSize(request.getFileSize());
        task.setChunkSize(chunkSize);
        task.setTotalChunks(totalChunks);
        task.setUploadedChunks(0);
        task.setTargetFolderId(folderId);
        task.setStatus(0);
        task.setExpireTime(now.plusHours(appProperties.getUpload().getExpireHours()));
        task.setCreateTime(now);
        task.setUpdateTime(now);
        uploadTaskMapper.insert(task);
        return new UploadInitVO(task.getUploadId(), chunkSize, totalChunks, List.of(), task.getExpireTime());
    }

    @Override
    public UploadStatusVO status(String uploadId) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        ensureActive(task);
        List<Integer> uploaded;
        if (task.getStatus() != null && task.getStatus() == 1) {
            uploaded = java.util.stream.IntStream.range(0, task.getTotalChunks()).boxed().toList();
        } else {
            uploaded = uploadChunkMapper.selectByUploadId(uploadId).stream()
                    .map(UploadChunk::getChunkIndex).sorted().toList();
        }
        return new UploadStatusVO(uploadId, task.getStatus(), task.getTotalChunks(), uploaded, task.getExpireTime());
    }

    @Override
    public UploadStatusVO uploadChunk(String uploadId, int chunkIndex, MultipartFile chunk, String chunkSha256) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        ensureActive(task);
        if (chunkIndex < 0 || chunkIndex >= task.getTotalChunks()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "分片序号不合法");
        }
        long expectedSize = expectedChunkSize(task, chunkIndex);
        if (chunk == null || chunk.isEmpty() || chunk.getSize() != expectedSize) {
            throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
        }
        byte[] bytes;
        try {
            bytes = chunk.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "读取分片失败");
        }
        String digest = sha256Hex(bytes);
        if (StringUtils.hasText(chunkSha256) && !chunkSha256.equalsIgnoreCase(digest)) {
            throw new BusinessException(ResultCode.UPLOAD_HASH_MISMATCH);
        }
        String key = "chunks/" + uploadId + "/" + chunkIndex;
        storageService.putObject(key, new ByteArrayInputStream(bytes), bytes.length, "application/octet-stream");
        UploadChunk existing = uploadChunkMapper.selectOne(Wrappers.<UploadChunk>lambdaQuery()
                .eq(UploadChunk::getUploadId, uploadId)
                .eq(UploadChunk::getChunkIndex, chunkIndex));
        if (existing == null) {
            UploadChunk record = new UploadChunk();
            record.setUploadId(uploadId);
            record.setChunkIndex(chunkIndex);
            record.setChunkSize(bytes.length);
            record.setChunkSha256(digest);
            record.setTempObjectKey(key);
            record.setStatus(1);
            record.setCreateTime(LocalDateTime.now());
            uploadChunkMapper.insert(record);
        } else {
            existing.setChunkSize(bytes.length);
            existing.setChunkSha256(digest);
            existing.setTempObjectKey(key);
            existing.setStatus(1);
            uploadChunkMapper.updateById(existing);
        }
        uploadTaskMapper.refreshUploadedChunks(uploadId);
        List<Integer> uploaded = uploadChunkMapper.selectByUploadId(uploadId).stream()
                .map(UploadChunk::getChunkIndex).sorted().toList();
        return new UploadStatusVO(uploadId, task.getStatus(), task.getTotalChunks(), uploaded, task.getExpireTime());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO merge(String uploadId, Long fileId) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        if (task.getStatus() != null && task.getStatus() == 1) {
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND, "上传会话已完成");
        }
        ensureActive(task);
        List<UploadChunk> chunks = new ArrayList<>(uploadChunkMapper.selectByUploadId(uploadId));
        if (chunks.size() != task.getTotalChunks()) {
            throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
        }
        chunks.sort(Comparator.comparing(UploadChunk::getChunkIndex));
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i).getChunkIndex() != i) {
                throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
            }
        }
        // 覆盖上传：目标文件必须存在且属于当前用户；新建上传沿用原目录与文件名校验
        FileInfo target = fileId == null ? null : requireOwnedFile(userId, fileId);
        long folderId = task.getTargetFolderId() == null ? 0L : task.getTargetFolderId();
        if (target == null) {
            checkFolder(userId, folderId);
            ensureNameAvailable(userId, folderId, task.getFileName(), null);
        } else {
            folderId = target.getFolderId() == null ? 0L : target.getFolderId();
        }
        // 覆盖上传沿用原文件名（扩展名、MIME 由原名决定），新建上传使用请求中的文件名
        String fileName = target == null ? task.getFileName() : target.getName();
        String mime = mimeOf(fileName);
        SysUser user = requireUser(userId);
        long oldSize = target == null || target.getSize() == null ? 0L : target.getSize();
        // 覆盖上传按大小差值占用配额；新建上传等同于全额占用
        long delta = task.getFileSize() - oldSize;
        if (delta > 0) {
            ensureQuota(user, delta);
        }
        String sha = task.getFileSha256().toLowerCase();
        String objectKey = objectKeyOf(sha);
        // 先合并到私有临时键并校验 SHA-256，校验通过后才写入内容寻址的正式键；
        // 这样即使最终对象已被其他用户的同内容文件占用，也不会在校验失败时误删共享对象。
        String tempKey = "tmp/merge/" + uploadId + "-" + UUID.randomUUID();
        List<String> keys = chunks.stream().map(UploadChunk::getTempObjectKey).toList();
        try (ChunkInputStream source = new ChunkInputStream(keys, storageService);
             DigestInputStream digest = new DigestInputStream(source, messageDigest())) {
            storageService.putObject(tempKey, digest, task.getFileSize(), mime);
            String actual = HexFormat.of().formatHex(digest.getMessageDigest().digest());
            if (!actual.equalsIgnoreCase(task.getFileSha256())) {
                throw new BusinessException(ResultCode.UPLOAD_HASH_MISMATCH);
            }
            storageService.copyObject(tempKey, objectKey, task.getFileSize(), mime);
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "分片合并失败");
        } finally {
            safeDelete(tempKey);
        }
        FileInfo file;
        String action;
        String detail;
        if (target == null) {
            // 新建文件：插入 file_info 并记录 version 1 初始快照
            file = new FileInfo();
            file.setUserId(userId);
            file.setFolderId(folderId);
            file.setName(fileName);
            file.setExt(extOf(fileName));
            file.setSize(task.getFileSize());
            file.setSha256(sha);
            file.setObjectKey(objectKey);
            file.setMimeType(mime);
            file.setCurrentVersion(1);
            file.setCreateTime(LocalDateTime.now());
            file.setUpdateTime(LocalDateTime.now());
            fileInfoMapper.insert(file);
            insertVersion(file, 1, "初始版本");
            action = "upload";
            detail = "上传文件:" + fileName;
        } else {
            // 覆盖上传：保留文件 ID、目录与名称，更新内容并生成新版本
            file = target;
            int newVersion = ensureMaxVersion(file) + 1;
            file.setSize(task.getFileSize());
            file.setSha256(sha);
            file.setObjectKey(objectKey);
            file.setExt(extOf(fileName));
            file.setMimeType(mime);
            file.setCurrentVersion(newVersion);
            file.setUpdateTime(LocalDateTime.now());
            fileInfoMapper.updateById(file);
            insertVersion(file, newVersion, "覆盖上传");
            trimVersions(file.getId());
            action = "overwrite-upload";
            detail = "覆盖上传文件:" + fileName;
        }
        // 配额按差值调整：变大走条件更新（不足报 30002 并回滚），变小直接扣减
        adjustQuota(userId, delta);
        task.setStatus(1);
        task.setUploadedChunks(task.getTotalChunks());
        task.setUpdateTime(LocalDateTime.now());
        uploadTaskMapper.updateById(task);
        uploadChunkMapper.delete(Wrappers.<UploadChunk>lambdaQuery().eq(UploadChunk::getUploadId, uploadId));
        storageService.deleteAll(chunks.stream().map(UploadChunk::getTempObjectKey).toList());
        operationLogService.record(userId, "file", action, "file", file.getId(), detail);
        return FileVO.from(file);
    }

    @Override
    public FileVO createFile(String name, Long folderId, String content) {
        Long userId = SecurityUtils.currentUserId();
        String fileName = name.trim();
        // 先走上传通用白名单（扩展名 + MIME，安全边界与上传一致），再限制可在线创建的产品类型
        uploadPolicy.validate(fileName, null);
        if (!CREATE_ALLOWED_EXTENSIONS.contains(extOf(fileName))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持创建 md、txt、csv 类型文件");
        }
        long targetFolderId = folderId == null ? 0L : folderId;
        checkFolder(userId, targetFolderId);
        ensureNameAvailable(userId, targetFolderId, fileName, null);
        byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
        SysUser user = requireUser(userId);
        ensureQuota(user, bytes.length);
        String sha = sha256Hex(bytes);
        String objectKey = objectKeyOf(sha);
        String mime = mimeOf(fileName);
        storageService.putObject(objectKey, new ByteArrayInputStream(bytes), bytes.length, mime);
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(targetFolderId);
        file.setName(fileName);
        file.setExt(extOf(fileName));
        file.setSize((long) bytes.length);
        file.setSha256(sha);
        file.setObjectKey(objectKey);
        file.setMimeType(mime);
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        insertVersion(file, 1, "初始版本");
        adjustQuota(userId, bytes.length);
        operationLogService.record(userId, "file", "create", "file", file.getId(), "创建文件:" + fileName);
        return FileVO.from(file);
    }

    private FileInfo requireOwnedFile(Long userId, Long fileId) {
        FileInfo file = fileInfoMapper.selectById(fileId);
        if (file == null || !userId.equals(file.getUserId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        return file;
    }

    /** 按文件当前内容插入一条版本快照。 */
    private void insertVersion(FileInfo file, int versionNo, String remark) {
        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNo(versionNo);
        version.setObjectKey(file.getObjectKey());
        version.setSize(file.getSize());
        version.setSha256(file.getSha256());
        version.setRemark(remark);
        version.setCreateTime(LocalDateTime.now());
        fileVersionMapper.insert(version);
    }

    /** 返回文件当前最大版本号；尚无版本记录时先把当前内容补记为初始版本。 */
    private int ensureMaxVersion(FileInfo file) {
        FileVersion latest = fileVersionMapper.selectOne(Wrappers.<FileVersion>lambdaQuery()
                .eq(FileVersion::getFileId, file.getId())
                .orderByDesc(FileVersion::getVersionNo)
                .last("LIMIT 1"));
        if (latest == null) {
            int version = file.getCurrentVersion() == null ? 1 : file.getCurrentVersion();
            insertVersion(file, version, "初始版本");
            return version;
        }
        return latest.getVersionNo() == null ? 0 : latest.getVersionNo();
    }

    /** 只保留最近 MAX_VERSION_ROWS 条版本记录，只删记录不删对象（内容寻址共享，GC 债见 FileVersionServiceImpl 注释）。 */
    private void trimVersions(Long fileId) {
        List<FileVersion> versions = fileVersionMapper.selectList(Wrappers.<FileVersion>lambdaQuery()
                .eq(FileVersion::getFileId, fileId)
                .orderByDesc(FileVersion::getVersionNo));
        if (versions.size() <= MAX_VERSION_ROWS) {
            return;
        }
        List<FileVersion> expired = versions.subList(MAX_VERSION_ROWS, versions.size());
        List<Long> expiredIds = expired.stream().map(FileVersion::getId).toList();
        fileVersionMapper.deleteByIds(expiredIds);
        expired.stream().map(FileVersion::getObjectKey).forEach(storageGcService::deleteIfUnreferenced);
    }

    /** 按大小差值调整用户已用配额：变大走条件更新（不足报 30002），变小直接扣减。 */
    private void adjustQuota(Long userId, long delta) {
        if (delta == 0) {
            return;
        }
        if (delta > 0) {
            if (sysUserMapper.increaseUsedBytesWithinQuota(userId, delta) == 0) {
                throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
            }
        } else {
            sysUserMapper.decreaseUsedBytes(userId, -delta);
        }
    }

    private void safeDelete(String key) {
        try {
            storageService.delete(key);
        } catch (RuntimeException ignored) {
            // 临时对象清理失败不掩盖主流程结果。
        }
    }

    private FileInfo findSource(Long userId, String sha, long size) {
        List<FileInfo> own = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getSha256, sha)
                .eq(FileInfo::getSize, size)
                .last("LIMIT 1"));
        if (!own.isEmpty()) {
            return own.get(0);
        }
        List<FileInfo> global = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getSha256, sha)
                .eq(FileInfo::getSize, size)
                .last("LIMIT 1"));
        return global.isEmpty() ? null : global.get(0);
    }

    private UploadTask requireTask(Long userId, String uploadId) {
        UploadTask task = uploadTaskMapper.selectByUploadId(uploadId);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND);
        }
        return task;
    }

    private void ensureActive(UploadTask task) {
        if ((task.getStatus() != null && task.getStatus() == 2)
                || task.getExpireTime() == null || task.getExpireTime().isBefore(LocalDateTime.now())) {
            if (task.getStatus() == null || task.getStatus() != 2) {
                task.setStatus(2);
                task.setUpdateTime(LocalDateTime.now());
                uploadTaskMapper.updateById(task);
            }
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND);
        }
    }

    private long expectedChunkSize(UploadTask task, int chunkIndex) {
        long chunkSize = task.getChunkSize();
        if (chunkIndex < task.getTotalChunks() - 1) {
            return chunkSize;
        }
        return task.getFileSize() - chunkSize * (task.getTotalChunks() - 1);
    }

    private int normalizeChunkSize(int requested) {
        int max = appProperties.getChunk().getSize();
        if (requested <= 0) {
            return max;
        }
        if (requested > max) {
            return max;
        }
        return Math.max(requested, MIN_CHUNK_SIZE);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }

    private void checkFolder(Long userId, long folderId) {
        if (folderId == 0L) {
            return;
        }
        Folder folder = folderMapper.selectById(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
    }

    private void ensureQuota(SysUser user, long size) {
        if (user.getUsedBytes() == null) {
            user.setUsedBytes(0L);
        }
        if (user.getQuotaBytes() == null || user.getUsedBytes() + size > user.getQuotaBytes()) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
    }

    private void ensureNameAvailable(Long userId, Long folderId, String name, Long excludeId) {
        Long count = fileInfoMapper.selectCount(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folderId)
                .eq(FileInfo::getName, name)
                .ne(excludeId != null, FileInfo::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.FILE_NAME_EXISTS);
        }
    }

    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase() : "";
    }

    private String mimeOf(String name) {
        String guessed = URLConnection.guessContentTypeFromName(name);
        return StringUtils.hasText(guessed) ? guessed : "application/octet-stream";
    }

    private String objectKeyOf(String sha) {
        return sha.substring(0, 2) + "/" + sha.substring(2, 4) + "/" + sha;
    }

    private String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "摘要算法不可用");
        }
    }

    private MessageDigest messageDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "摘要算法不可用");
        }
    }

    /** 顺序读取多个分片对象，合并为一个输入流。 */
    private static class ChunkInputStream extends InputStream {

        private final List<String> keys;
        private final StorageService storage;
        private int index = -1;
        private InputStream current;

        ChunkInputStream(List<String> keys, StorageService storage) {
            this.keys = keys;
            this.storage = storage;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n == -1 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            while (true) {
                if (current == null) {
                    index++;
                    if (index >= keys.size()) {
                        return -1;
                    }
                    current = storage.getObject(keys.get(index));
                }
                int n = current.read(buffer, offset, length);
                if (n > 0) {
                    return n;
                }
                current.close();
                current = null;
            }
        }

        @Override
        public void close() throws IOException {
            if (current != null) {
                current.close();
            }
        }
    }
}
