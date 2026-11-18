package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.dto.AdminConfigUpdateRequest;
import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.entity.SysConfig;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.AdminMapper;
import com.duan.clouddrive.mapper.OperationLogMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysConfigMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.AdminService;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.service.TokenVersionService;
import com.duan.clouddrive.vo.AdminConfigVO;
import com.duan.clouddrive.vo.AdminShareVO;
import com.duan.clouddrive.vo.AdminStatsVO;
import com.duan.clouddrive.vo.AdminUserVO;
import com.duan.clouddrive.vo.OperationLogVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    /** 管理端操作日志统一模块名。 */
    private static final String MODULE_ADMIN = "admin";
    private static final String TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private final SysUserMapper sysUserMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final OperationLogMapper operationLogMapper;
    private final SysConfigMapper sysConfigMapper;
    private final AdminMapper adminMapper;
    private final PasswordEncoder passwordEncoder;
    private final OperationLogService operationLogService;
    private final FileInfoMapper fileInfoMapper;
    private final AppProperties appProperties;
    private final TokenVersionService tokenVersionService;
    private final SysConfigService sysConfigService;

    @Override
    public PageResult<AdminUserVO> listUsers(String search, int page, int size) {
        int current = normalizePage(page);
        int pageSize = normalizeSize(size);
        String keyword = StringUtils.hasText(search) ? search.trim() : null;
        var wrapper = Wrappers.<SysUser>lambdaQuery()
                .and(keyword != null, q -> q.like(SysUser::getUsername, keyword)
                        .or()
                        .like(SysUser::getNickname, keyword))
                .orderByDesc(SysUser::getId);
        IPage<SysUser> result = sysUserMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<AdminUserVO> records = result.getRecords().stream().map(AdminUserVO::from).collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUserStatus(Long id, Integer status) {
        Long adminId = SecurityUtils.currentUserId();
        if (adminId.equals(id)) {
            throw new BusinessException(ResultCode.ADMIN_SELF_OPERATION_FORBIDDEN);
        }
        SysUser user = requireUser(id);
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(status);
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        if (Integer.valueOf(0).equals(status)) {
            // TD1：禁用后立即失效该用户全部已签发 Token
            tokenVersionService.bump(id);
        }
        String action = Integer.valueOf(1).equals(status) ? "启用用户:" : "禁用用户:";
        operationLogService.record(adminId, MODULE_ADMIN, "user_status", "user", id, action + user.getUsername());
    }

    @Override
    public void updateUserQuota(Long id, Long quotaBytes) {
        Long adminId = SecurityUtils.currentUserId();
        SysUser user = requireUser(id);
        if (quotaBytes == null || quotaBytes < 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配额不能为负数");
        }
        long used = user.getUsedBytes() == null ? 0L : user.getUsedBytes();
        if (quotaBytes < used) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配额不能小于已用空间");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setQuotaBytes(quotaBytes);
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        operationLogService.record(adminId, MODULE_ADMIN, "user_quota", "user", id,
                "调整配额为 " + quotaBytes + " 字节");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetUserPassword(Long id, String newPassword) {
        Long adminId = SecurityUtils.currentUserId();
        SysUser user = requireUser(id);
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 20) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "密码长度需为 6-20 位");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(newPassword));
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        // TD1：重置密码后该用户全部已签发 Token 立即失效
        tokenVersionService.bump(id);
        // 日志 detail 严禁包含密码明文
        operationLogService.record(adminId, MODULE_ADMIN, "user_password", "user", id,
                "重置用户密码:" + user.getUsername());
    }

    @Override
    public PageResult<AdminShareVO> listShares(Integer status, String keyword, int page, int size) {
        int current = normalizePage(page);
        int pageSize = normalizeSize(size);
        String code = StringUtils.hasText(keyword) ? keyword.trim() : null;
        var wrapper = Wrappers.<ShareLink>lambdaQuery()
                .eq(status != null, ShareLink::getStatus, status)
                .like(code != null, ShareLink::getShareCode, code)
                .orderByDesc(ShareLink::getCreateTime)
                .orderByDesc(ShareLink::getId);
        IPage<ShareLink> result = shareLinkMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<ShareLink> shares = result.getRecords();
        Map<Long, String> usernames = loadUsernames(shares.stream().map(ShareLink::getUserId).collect(Collectors.toList()));
        LocalDateTime now = LocalDateTime.now();
        Map<Long, Long> fileSizes = loadTargetFileSizes(shares);
        String baseUrl = appProperties.getShare().getPublicBaseUrl();
        List<AdminShareVO> records = shares.stream()
                .map(share -> AdminShareVO.from(share, usernames.get(share.getUserId()),
                        baseUrl + share.getShareCode(), fileSizes.get(share.getTargetId()), now))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public void cancelShare(Long id) {
        Long adminId = SecurityUtils.currentUserId();
        ShareLink share = shareLinkMapper.selectById(id);
        if (share == null) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        shareLinkMapper.update(null, Wrappers.<ShareLink>lambdaUpdate()
                .eq(ShareLink::getId, id)
                .set(ShareLink::getStatus, 0)
                .set(ShareLink::getUpdateTime, LocalDateTime.now()));
        operationLogService.record(adminId, MODULE_ADMIN, "share_cancel", "share", id,
                "强制取消分享:" + share.getShareCode());
    }

    @Override
    public PageResult<OperationLogVO> listLogs(Long userId, String module, String startTime, String endTime,
                                               int page, int size) {
        int current = normalizePage(page);
        int pageSize = normalizeSize(size);
        LocalDateTime start = parseTime(startTime, "startTime");
        LocalDateTime end = parseTime(endTime, "endTime");
        String moduleFilter = StringUtils.hasText(module) ? module.trim() : null;
        var wrapper = Wrappers.<OperationLog>lambdaQuery()
                .eq(userId != null, OperationLog::getUserId, userId)
                .eq(moduleFilter != null, OperationLog::getModule, moduleFilter)
                .ge(start != null, OperationLog::getCreateTime, start)
                .le(end != null, OperationLog::getCreateTime, end)
                .orderByDesc(OperationLog::getCreateTime)
                .orderByDesc(OperationLog::getId);
        IPage<OperationLog> result = operationLogMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<OperationLog> logs = result.getRecords();
        Map<Long, String> usernames = loadUsernames(logs.stream().map(OperationLog::getUserId).collect(Collectors.toList()));
        List<OperationLogVO> records = logs.stream()
                .map(logEntity -> OperationLogVO.from(logEntity, usernames.get(logEntity.getUserId())))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public AdminStatsVO stats() {
        AdminStatsVO vo = new AdminStatsVO();
        vo.setUserCount(adminMapper.countUsers());
        vo.setFileCount(adminMapper.countFiles());
        vo.setFileSizeTotal(adminMapper.sumFileSize());
        vo.setShareCount(adminMapper.countShares());
        vo.setActiveShareCount(adminMapper.countActiveShares());
        vo.setDownloadCountTotal(adminMapper.sumDownloadCount());
        vo.setLogCount(adminMapper.countOperationLogs());
        return vo;
    }

    @Override
    public List<AdminConfigVO> listConfigs() {
        return sysConfigMapper.selectList(Wrappers.<SysConfig>lambdaQuery().orderByAsc(SysConfig::getId))
                .stream()
                .map(AdminConfigVO::from)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AdminConfigVO> updateConfigs(List<AdminConfigUpdateRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配置列表不能为空");
        }
        Map<String, SysConfig> existing = sysConfigMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysConfig::getConfigKey, Function.identity(), (a, b) -> a));
        List<String> updatedKeys = new ArrayList<>();
        for (AdminConfigUpdateRequest item : items) {
            if (item == null || !StringUtils.hasText(item.getConfigKey())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "配置键不能为空");
            }
            String key = item.getConfigKey().trim();
            if (key.length() > 64) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "配置键长度不能超过 64");
            }
            if (item.getConfigValue() == null || item.getConfigValue().trim().isEmpty()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "配置值不能为空");
            }
            if (item.getConfigValue().length() > 500) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "配置值长度不能超过 500");
            }
            SysConfig config = existing.get(key);
            if (config == null) {
                // 管理端只允许修改已存在的配置项；未知 key 直接忽略（不新增配置行），避免拼写错误静默造数据
                log.info("忽略未知配置项: {}", key);
                continue;
            }
            SysConfig update = new SysConfig();
            update.setId(config.getId());
            update.setConfigValue(item.getConfigValue());
            update.setUpdateTime(LocalDateTime.now());
            sysConfigMapper.updateById(update);
            updatedKeys.add(key);
        }
        Long adminId = SecurityUtils.currentUserId();
        operationLogService.record(adminId, MODULE_ADMIN, "config_update", "config", null,
                updatedKeys.isEmpty() ? "无有效配置项" : "更新配置:" + String.join(",", updatedKeys));
        // 阶段 C 审查修复：配置修改后立即生效（SysConfigService 有 60 秒本地缓存）
        sysConfigService.invalidate();
        return listConfigs();
    }

    private SysUser requireUser(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }

    /** 批量加载文件分享的目标文件大小（文件夹分享无单文件大小）。 */
    private Map<Long, Long> loadTargetFileSizes(List<ShareLink> shares) {
        List<Long> ids = shares.stream()
                .filter(share -> Integer.valueOf(1).equals(share.getTargetType()))
                .map(ShareLink::getTargetId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return fileInfoMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(FileInfo::getId, FileInfo::getSize, (a, b) -> a));
    }

    /** 批量回填用户名；用户已删除或 userId 为空时对应 key 缺失，VO 侧为 null。 */
    private Map<Long, String> loadUsernames(Collection<Long> userIds) {
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sysUserMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername, (a, b) -> a));
    }

    private LocalDateTime parseTime(String text, String field) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), DateTimeFormatter.ofPattern(TIME_PATTERN));
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, field + " 时间格式应为 " + TIME_PATTERN);
        }
    }

    private int normalizePage(int page) {
        return page < 1 ? 1 : page;
    }

    private int normalizeSize(int size) {
        if (size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
