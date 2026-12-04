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
import com.duan.clouddrive.vo.AdminDashboardVO;
import com.duan.clouddrive.vo.AdminFileVO;
import com.duan.clouddrive.vo.AdminShareVO;
import com.duan.clouddrive.vo.AdminStatsVO;
import com.duan.clouddrive.vo.AdminUserVO;
import com.duan.clouddrive.vo.OperationLogVO;
import com.duan.clouddrive.service.support.StatsSupport;
import com.duan.clouddrive.service.support.FileCategorySupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
    public AdminDashboardVO dashboard() {
        AdminDashboardVO vo = new AdminDashboardVO();
        int retention = sysConfigService.recycleRetentionDays();
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retention);

        AdminDashboardVO.Kpi kpi = new AdminDashboardVO.Kpi();
        Map<String, Object> userKpi = adminMapper.userKpi();
        kpi.setUserCount(StatsSupport.asLong(userKpi.get("user_count")));
        kpi.setDisabledUserCount(StatsSupport.asLong(userKpi.get("disabled_count")));
        Map<String, Object> fileKpi = adminMapper.fileKpi();
        kpi.setFileCount(StatsSupport.asLong(fileKpi.get("file_count")));
        kpi.setFileSizeTotal(StatsSupport.asLong(fileKpi.get("size_total")));
        kpi.setFolderCount(adminMapper.countFolders());
        Map<String, Object> shareKpi = adminMapper.shareKpi();
        kpi.setShareCount(StatsSupport.asLong(shareKpi.get("share_count")));
        kpi.setActiveShareCount(StatsSupport.asLong(shareKpi.get("active_count")));
        kpi.setDownloadCountTotal(StatsSupport.asLong(shareKpi.get("download_total")));
        Map<String, Object> today = adminMapper.todayUpload();
        kpi.setTodayUploadCount(StatsSupport.asLong(today.get("cnt")));
        kpi.setTodayUploadSize(StatsSupport.asLong(today.get("size_bytes")));
        vo.setKpi(kpi);

        vo.setUploadTrend(fillDaily(adminMapper.uploadTrend30(), 30, true));
        vo.setDownloadTrend(fillDaily(adminMapper.downloadTrend30(), 30, false));
        vo.setTypeDistribution(buildTypeSlices(adminMapper.typeDistributionAll(), kpi.getFileSizeTotal()));
        vo.setTopFolders(buildTopFolders(adminMapper.allFolders(), adminMapper.fileAggByFolder()));
        vo.setTopFiles(buildTopFiles(adminMapper.topFiles()));
        vo.setSizeDistribution(buildSizeBuckets(adminMapper.sizeBuckets()));
        vo.setShareStatus(buildShareStatus(adminMapper.shareStatusAll()));
        vo.setTopShares(buildTopShares(adminMapper.topShares7d()));
        vo.setAnomalies(buildAnomalies(adminMapper.recentAccessLogs()));

        List<AdminDashboardVO.UserUsage> usage = new ArrayList<>();
        for (Map<String, Object> row : adminMapper.userUsage(cutoff)) {
            AdminDashboardVO.UserUsage item = new AdminDashboardVO.UserUsage();
            item.setUserId(StatsSupport.asLong(row.get("user_id")));
            item.setUsername(StatsSupport.asString(row.get("username")));
            item.setUsedBytes(StatsSupport.asLong(row.get("used_bytes")));
            item.setRecycleBytes(StatsSupport.asLong(row.get("recycle_bytes")));
            item.setQuotaBytes(StatsSupport.asLong(row.get("quota_bytes")));
            item.setRatio(item.getQuotaBytes() > 0
                    ? StatsSupport.ratio(item.getUsedBytes(), item.getQuotaBytes()) : 0d);
            usage.add(item);
        }
        vo.setUserUsage(usage);

        AdminDashboardVO.Recycle recycle = new AdminDashboardVO.Recycle();
        Map<String, Object> recycleRow = adminMapper.recycleSummary(cutoff);
        recycle.setCount(StatsSupport.asLong(recycleRow.get("cnt")));
        recycle.setSizeBytes(StatsSupport.asLong(recycleRow.get("size_bytes")));
        recycle.setRetentionDays(retention);
        vo.setRecycle(recycle);
        return vo;
    }

    @Override
    public List<AdminFileVO> searchFiles(String category, Long sizeMin, Long sizeMax,
                                         String keyword, Long folderId, int limit) {
        String normalizedCategory = StringUtils.hasText(category) ? category.trim() : null;
        List<String> exts = FileCategorySupport.extsFor(normalizedCategory);
        List<String> excludeExts = FileCategorySupport.excludeFor(normalizedCategory);
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return adminMapper.searchFiles(
                StringUtils.hasText(keyword) ? keyword.trim() : null,
                folderId,
                sizeMin != null && sizeMin >= 0 ? sizeMin : null,
                sizeMax != null && sizeMax >= 0 ? sizeMax : null,
                exts,
                excludeExts,
                safeLimit);
    }

    private List<AdminDashboardVO.TrendPoint> fillDaily(List<Map<String, Object>> rows, int days, boolean withSize) {
        Map<LocalDate, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> row : rows) {
            LocalDate day = StatsSupport.asLocalDate(row.get("day"));
            if (day != null) {
                byDate.put(day, row);
            }
        }
        List<AdminDashboardVO.TrendPoint> points = new ArrayList<>(days);
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = byDate.get(day);
            AdminDashboardVO.TrendPoint point = new AdminDashboardVO.TrendPoint();
            point.setDate(StatsSupport.dateText(day));
            point.setCount(row == null ? 0L : StatsSupport.asLong(row.get("cnt")));
            point.setSizeBytes(withSize && row != null ? StatsSupport.asLong(row.get("size_bytes")) : 0L);
            points.add(point);
        }
        return points;
    }

    private List<AdminDashboardVO.Slice> buildTypeSlices(List<Map<String, Object>> rows, long totalSize) {
        List<AdminDashboardVO.Slice> slices = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String label = StatsSupport.asString(row.get("type_name"));
            AdminDashboardVO.Slice slice = new AdminDashboardVO.Slice();
            slice.setKey(label);
            slice.setLabel(label);
            slice.setCount(StatsSupport.asLong(row.get("cnt")));
            slice.setSizeBytes(StatsSupport.asLong(row.get("size_bytes")));
            slice.setRatio(StatsSupport.ratio(slice.getSizeBytes(), totalSize));
            slices.add(slice);
        }
        return slices;
    }

    /** 目录子树占用：把每个目录的直属文件向上累加到所有祖先，再取 TOP10，其余合并。 */
    private List<AdminDashboardVO.RankItem> buildTopFolders(List<Map<String, Object>> folders,
                                                            List<Map<String, Object>> fileAgg) {
        Map<Long, FolderNode> nodes = new HashMap<>();
        for (Map<String, Object> row : folders) {
            long id = StatsSupport.asLong(row.get("id"));
            Long parentId = row.get("parent_id") == null ? null : StatsSupport.asLong(row.get("parent_id"));
            nodes.put(id, new FolderNode(id, parentId,
                    StatsSupport.asString(row.get("name")), StatsSupport.asString(row.get("path"))));
        }
        long rootSize = 0L;
        long rootCount = 0L;
        for (Map<String, Object> row : fileAgg) {
            long folderId = StatsSupport.asLong(row.get("folder_id"));
            long size = StatsSupport.asLong(row.get("size_bytes"));
            long count = StatsSupport.asLong(row.get("cnt"));
            if (folderId == 0L) {
                rootSize += size;
                rootCount += count;
                continue;
            }
            FolderNode node = nodes.get(folderId);
            while (node != null) {
                node.size += size;
                node.count += count;
                node = node.parentId == null ? null : nodes.get(node.parentId);
            }
        }
        List<AdminDashboardVO.RankItem> items = new ArrayList<>();
        if (rootSize > 0 || rootCount > 0) {
            items.add(rank(0L, "根目录", "直接位于根目录的文件", rootSize, rootCount));
        }
        for (FolderNode node : nodes.values()) {
            if (node.size > 0 || node.count > 0) {
                items.add(rank(node.id, node.name, node.path, node.size, node.count));
            }
        }
        items.sort(Comparator.comparingLong(AdminDashboardVO.RankItem::getSizeBytes).reversed());
        if (items.size() <= 10) {
            return items;
        }
        List<AdminDashboardVO.RankItem> result = new ArrayList<>(items.subList(0, 10));
        long restSize = 0L;
        long restCount = 0L;
        for (AdminDashboardVO.RankItem item : items.subList(10, items.size())) {
            restSize += item.getSizeBytes();
            restCount += item.getCount();
        }
        result.add(rank(null, "其他", "其余 " + (items.size() - 10) + " 个目录合并", restSize, restCount));
        return result;
    }

    private List<AdminDashboardVO.RankItem> buildTopFiles(List<Map<String, Object>> rows) {
        List<AdminDashboardVO.RankItem> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String owner = StatsSupport.asString(row.get("username"));
            String time = StatsSupport.dateTimeText(StatsSupport.asLocalDateTime(row.get("create_time")));
            items.add(rank(StatsSupport.asLong(row.get("id")), StatsSupport.asString(row.get("name")),
                    (owner == null ? "未知账号" : owner) + (time == null ? "" : " · " + time),
                    StatsSupport.asLong(row.get("size_bytes")), 1L));
        }
        return items;
    }

    private List<AdminDashboardVO.Bucket> buildSizeBuckets(List<Map<String, Object>> rows) {
        String[] labels = {"< 1 MB", "1–10 MB", "10–100 MB", "100 MB–1 GB", "> 1 GB"};
        long[] counts = new long[labels.length];
        long[] sizes = new long[labels.length];
        for (Map<String, Object> row : rows) {
            int index = StatsSupport.asInt(row.get("bucket"));
            if (index >= 0 && index < labels.length) {
                counts[index] = StatsSupport.asLong(row.get("cnt"));
                sizes[index] = StatsSupport.asLong(row.get("size_bytes"));
            }
        }
        List<AdminDashboardVO.Bucket> buckets = new ArrayList<>(labels.length);
        for (int i = 0; i < labels.length; i++) {
            AdminDashboardVO.Bucket bucket = new AdminDashboardVO.Bucket();
            bucket.setLabel(labels[i]);
            bucket.setCount(counts[i]);
            bucket.setSizeBytes(sizes[i]);
            buckets.add(bucket);
        }
        return buckets;
    }

    private List<AdminDashboardVO.Slice> buildShareStatus(List<Map<String, Object>> rows) {
        Map<String, Long> counts = new HashMap<>();
        long total = 0L;
        for (Map<String, Object> row : rows) {
            String state = StatsSupport.asString(row.get("state"));
            long count = StatsSupport.asLong(row.get("cnt"));
            counts.put(state, count);
            total += count;
        }
        LinkedHashMap<String, String> labels = new LinkedHashMap<>();
        labels.put("active", "有效");
        labels.put("expiring", "3 天内到期");
        labels.put("expired", "已过期");
        labels.put("cancelled", "已取消");
        labels.put("exhausted", "次数用尽");
        List<AdminDashboardVO.Slice> slices = new ArrayList<>();
        long grandTotal = total;
        labels.forEach((key, label) -> {
            long count = counts.getOrDefault(key, 0L);
            AdminDashboardVO.Slice slice = new AdminDashboardVO.Slice();
            slice.setKey(key);
            slice.setLabel(label);
            slice.setCount(count);
            slice.setRatio(StatsSupport.ratio(count, grandTotal));
            slices.add(slice);
        });
        return slices;
    }

    private List<AdminDashboardVO.RankItem> buildTopShares(List<Map<String, Object>> rows) {
        List<AdminDashboardVO.RankItem> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String username = StatsSupport.asString(row.get("username"));
            items.add(rank(StatsSupport.asLong(row.get("id")), StatsSupport.asString(row.get("share_code")),
                    username == null ? "未知账号" : username, 0L, StatsSupport.asLong(row.get("cnt"))));
        }
        return items;
    }

    /** 10 分钟滑动窗口：同 IP 同分享下载成功 ≥3 次，或提取码错误 ≥5 次。 */
    private List<AdminDashboardVO.AnomalyItem> buildAnomalies(List<Map<String, Object>> rows) {
        LinkedHashMap<String, List<AccessEvent>> groups = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            AccessEvent event = new AccessEvent();
            event.shareId = StatsSupport.asLong(row.get("share_id"));
            event.shareCode = StatsSupport.asString(row.get("share_code"));
            event.ip = StatsSupport.asString(row.get("visitor_ip"));
            event.action = StatsSupport.asString(row.get("action"));
            event.success = StatsSupport.asInt(row.get("success"));
            event.detail = StatsSupport.asString(row.get("detail"));
            event.time = StatsSupport.asLocalDateTime(row.get("create_time"));
            if (event.time == null) {
                continue;
            }
            String key = event.shareId + "|" + event.ip;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(event);
        }
        List<AdminDashboardVO.AnomalyItem> items = new ArrayList<>();
        for (List<AccessEvent> events : groups.values()) {
            Deque<LocalDateTime> downloads = new ArrayDeque<>();
            Deque<LocalDateTime> verifyFails = new ArrayDeque<>();
            long maxDownloads = 0L;
            long maxFails = 0L;
            LocalDateTime lastDownload = null;
            LocalDateTime lastFail = null;
            AccessEvent sample = events.get(0);
            for (AccessEvent event : events) {
                LocalDateTime threshold = event.time.minusMinutes(10);
                if ("DOWNLOAD".equals(event.action) && event.success == 1) {
                    downloads.addLast(event.time);
                    while (!downloads.isEmpty() && downloads.peekFirst().isBefore(threshold)) {
                        downloads.removeFirst();
                    }
                    if (downloads.size() > maxDownloads) {
                        maxDownloads = downloads.size();
                        lastDownload = event.time;
                    }
                } else if ("VIEW".equals(event.action) && event.success == 0 && "verify-fail".equals(event.detail)) {
                    verifyFails.addLast(event.time);
                    while (!verifyFails.isEmpty() && verifyFails.peekFirst().isBefore(threshold)) {
                        verifyFails.removeFirst();
                    }
                    if (verifyFails.size() > maxFails) {
                        maxFails = verifyFails.size();
                        lastFail = event.time;
                    }
                }
            }
            if (maxDownloads >= 3) {
                items.add(anomaly(sample, maxDownloads, "download", lastDownload));
            }
            if (maxFails >= 5) {
                items.add(anomaly(sample, maxFails, "verify-fail", lastFail));
            }
        }
        items.sort(Comparator.comparingLong(AdminDashboardVO.AnomalyItem::getHits).reversed());
        return items.size() > 10 ? new ArrayList<>(items.subList(0, 10)) : items;
    }

    private AdminDashboardVO.AnomalyItem anomaly(AccessEvent sample, long hits, String reason, LocalDateTime lastTime) {
        AdminDashboardVO.AnomalyItem item = new AdminDashboardVO.AnomalyItem();
        item.setIp(sample.ip);
        item.setShareId(sample.shareId);
        item.setShareCode(sample.shareCode);
        item.setHits(hits);
        item.setReason(reason);
        item.setLastTime(StatsSupport.dateTimeText(lastTime));
        return item;
    }

    private AdminDashboardVO.RankItem rank(Long id, String label, String detail, long sizeBytes, long count) {
        AdminDashboardVO.RankItem item = new AdminDashboardVO.RankItem();
        item.setId(id);
        item.setLabel(label);
        item.setDetail(detail);
        item.setSizeBytes(sizeBytes);
        item.setCount(count);
        return item;
    }

    private static final class FolderNode {
        private final long id;
        private final Long parentId;
        private final String name;
        private final String path;
        private long size;
        private long count;

        private FolderNode(long id, Long parentId, String name, String path) {
            this.id = id;
            this.parentId = parentId;
            this.name = name;
            this.path = path;
        }
    }

    private static final class AccessEvent {
        private long shareId;
        private String shareCode;
        private String ip;
        private String action;
        private int success;
        private String detail;
        private LocalDateTime time;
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
