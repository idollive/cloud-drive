package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.dto.ChangePasswordRequest;
import com.duan.clouddrive.dto.UpdateProfileRequest;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.UserStatsMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.service.TokenVersionService;
import com.duan.clouddrive.service.UserService;
import com.duan.clouddrive.service.support.StatsSupport;
import com.duan.clouddrive.vo.UserOverviewVO;
import com.duan.clouddrive.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper sysUserMapper;
    private final UserStatsMapper userStatsMapper;
    private final PasswordEncoder passwordEncoder;
    private final OperationLogService operationLogService;
    private final TokenVersionService tokenVersionService;
    private final SysConfigService sysConfigService;

    @Override
    public UserVO getMe() {
        return UserVO.from(requireCurrentUser());
    }

    @Override
    public UserVO updateProfile(UpdateProfileRequest request) {
        SysUser user = requireCurrentUser();
        if (request.getNickname() != null) {
            user.setNickname(request.getNickname());
        }
        if (request.getEmail() != null) {
            user.setEmail(request.getEmail());
        }
        if (StringUtils.hasText(request.getAvatar())) {
            user.setAvatar(request.getAvatar());
        }
        user.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(user);
        operationLogService.record(user.getId(), "user", "update-profile", "user", user.getId(), "修改个人资料");
        return UserVO.from(user);
    }

    @Override
    public void changePassword(ChangePasswordRequest request) {
        SysUser user = requireCurrentUser();
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.OLD_PASSWORD_ERROR);
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(request.getNewPassword()));
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        // TD1：改密后旧 Token 立即失效
        tokenVersionService.bump(user.getId());
        operationLogService.record(user.getId(), "user", "change-password", "user", user.getId(), "修改密码");
    }

    @Override
    public UserOverviewVO overview() {
        Long userId = SecurityUtils.currentUserId();
        int retention = sysConfigService.recycleRetentionDays();
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retention);

        UserOverviewVO vo = new UserOverviewVO();
        Map<String, Object> used = userStatsMapper.userUsed(userId);
        vo.setUsedBytes(StatsSupport.asLong(used.get("size_bytes")));
        Map<String, Object> quotaRow = userStatsMapper.userQuota(userId);
        vo.setQuotaBytes(quotaRow == null ? 0L : StatsSupport.asLong(quotaRow.get("quota_bytes")));

        Map<String, Object> recycle = userStatsMapper.userRecycle(userId, cutoff);
        vo.setRecycleCount(StatsSupport.asLong(recycle.get("cnt")));
        vo.setRecycleBytes(StatsSupport.asLong(recycle.get("size_bytes")));
        vo.setRetentionDays(retention);

        Map<String, Object> earliestRow = userStatsMapper.earliestRecycle(userId);
        Object earliestValue = earliestRow == null ? null : earliestRow.get("earliest");
        LocalDateTime earliest = StatsSupport.asLocalDateTime(earliestValue);
        if (earliest == null) {
            vo.setEarliestRecycleDays(0);
        } else {
            long elapsed = ChronoUnit.DAYS.between(earliest.toLocalDate(), LocalDate.now());
            long left = retention - elapsed;
            vo.setEarliestRecycleDays((int) Math.max(0L, Math.min(retention, left)));
        }

        vo.setTypeDistribution(buildTypeSlices(userStatsMapper.typeDistributionUser(userId), vo.getUsedBytes()));
        vo.setUploadTrend(fillTrend(userStatsMapper.uploadTrendUser(userId), 7, true));
        vo.setShareTrend(fillShareTrend(userStatsMapper.shareTrendUser(userId), 7));
        vo.setActivities(buildActivities(userStatsMapper.activities(userId)));
        vo.setShareStatus(buildShareStatus(userStatsMapper.shareStatusUser(userId)));
        vo.setRecommendations(buildRecommendations(userId, vo));
        vo.setActiveUploads(buildUploads(userStatsMapper.activeUploads(userId)));
        vo.setFailedUploads(buildUploads(userStatsMapper.failedUploads(userId)));
        return vo;
    }

    private List<UserOverviewVO.Slice> buildTypeSlices(List<Map<String, Object>> rows, long totalSize) {
        List<UserOverviewVO.Slice> slices = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String label = StatsSupport.asString(row.get("type_name"));
            UserOverviewVO.Slice slice = new UserOverviewVO.Slice();
            slice.setKey(label);
            slice.setLabel(label);
            slice.setCount(StatsSupport.asLong(row.get("cnt")));
            slice.setSizeBytes(StatsSupport.asLong(row.get("size_bytes")));
            slice.setRatio(StatsSupport.ratio(slice.getSizeBytes(), totalSize));
            slices.add(slice);
        }
        return slices;
    }

    private List<UserOverviewVO.TrendPoint> fillTrend(List<Map<String, Object>> rows, int days, boolean withSize) {
        Map<LocalDate, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> row : rows) {
            LocalDate day = StatsSupport.asLocalDate(row.get("day"));
            if (day != null) {
                byDate.put(day, row);
            }
        }
        List<UserOverviewVO.TrendPoint> points = new ArrayList<>(days);
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = byDate.get(day);
            UserOverviewVO.TrendPoint point = new UserOverviewVO.TrendPoint();
            point.setDate(StatsSupport.dateText(day));
            point.setCount(row == null ? 0L : StatsSupport.asLong(row.get("cnt")));
            point.setSizeBytes(withSize && row != null ? StatsSupport.asLong(row.get("size_bytes")) : 0L);
            points.add(point);
        }
        return points;
    }

    private List<UserOverviewVO.ShareTrendPoint> fillShareTrend(List<Map<String, Object>> rows, int days) {
        Map<LocalDate, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> row : rows) {
            LocalDate day = StatsSupport.asLocalDate(row.get("day"));
            if (day != null) {
                byDate.put(day, row);
            }
        }
        List<UserOverviewVO.ShareTrendPoint> points = new ArrayList<>(days);
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = byDate.get(day);
            UserOverviewVO.ShareTrendPoint point = new UserOverviewVO.ShareTrendPoint();
            point.setDate(StatsSupport.dateText(day));
            point.setViews(row == null ? 0L : StatsSupport.asLong(row.get("views")));
            point.setDownloads(row == null ? 0L : StatsSupport.asLong(row.get("downloads")));
            points.add(point);
        }
        return points;
    }

    private List<UserOverviewVO.ActivityItem> buildActivities(List<Map<String, Object>> rows) {
        List<UserOverviewVO.ActivityItem> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            UserOverviewVO.ActivityItem item = new UserOverviewVO.ActivityItem();
            item.setId(StatsSupport.asLong(row.get("id")));
            item.setModule(StatsSupport.asString(row.get("module")));
            item.setAction(StatsSupport.asString(row.get("action")));
            item.setDetail(StatsSupport.asString(row.get("detail")));
            item.setTime(StatsSupport.dateTimeText(StatsSupport.asLocalDateTime(row.get("create_time"))));
            items.add(item);
        }
        return items;
    }

    private List<UserOverviewVO.Slice> buildShareStatus(List<Map<String, Object>> rows) {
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
        List<UserOverviewVO.Slice> slices = new ArrayList<>();
        long grandTotal = total;
        labels.forEach((key, label) -> {
            long count = counts.getOrDefault(key, 0L);
            UserOverviewVO.Slice slice = new UserOverviewVO.Slice();
            slice.setKey(key);
            slice.setLabel(label);
            slice.setCount(count);
            slice.setRatio(StatsSupport.ratio(count, grandTotal));
            slices.add(slice);
        });
        return slices;
    }

    private List<UserOverviewVO.Recommendation> buildRecommendations(Long userId, UserOverviewVO vo) {
        List<UserOverviewVO.Recommendation> items = new ArrayList<>();
        Map<String, Object> stale = userStatsMapper.staleLargeFiles(userId);
        long staleCount = StatsSupport.asLong(stale.get("cnt"));
        long staleSize = StatsSupport.asLong(stale.get("size_bytes"));
        if (staleCount > 0) {
            UserOverviewVO.Recommendation item = new UserOverviewVO.Recommendation();
            item.setType("stale-large");
            item.setTitle("清理不常用的大文件");
            item.setDetail("超过 1 GB 且 180 天未修改（以修改时间近似）");
            item.setCount(staleCount);
            item.setReleaseBytes(staleSize);
            item.setHint("可释放空间 = 这些文件大小之和");
            items.add(item);
        }
        if (vo.getRecycleCount() > 0) {
            UserOverviewVO.Recommendation item = new UserOverviewVO.Recommendation();
            item.setType("recycle");
            item.setTitle("清空回收站");
            item.setDetail("回收站内文件将在保留期后自动删除");
            item.setCount(vo.getRecycleCount());
            item.setReleaseBytes(vo.getRecycleBytes());
            item.setHint("删除前请确认没有需要恢复的文件");
            items.add(item);
        }
        return items;
    }

    private List<UserOverviewVO.UploadItem> buildUploads(List<Map<String, Object>> rows) {
        List<UserOverviewVO.UploadItem> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            UserOverviewVO.UploadItem item = new UserOverviewVO.UploadItem();
            item.setUploadId(StatsSupport.asString(row.get("upload_id")));
            item.setFileName(StatsSupport.asString(row.get("file_name")));
            item.setFileSize(StatsSupport.asLong(row.get("file_size")));
            item.setStatus(StatsSupport.asInt(row.get("status")));
            item.setExpireTime(StatsSupport.dateTimeText(StatsSupport.asLocalDateTime(row.get("expire_time"))));
            long total = StatsSupport.asLong(row.get("total_chunks"));
            long uploaded = StatsSupport.asLong(row.get("uploaded_chunks"));
            item.setProgress(total > 0 ? (int) Math.max(0L, Math.min(100L, uploaded * 100L / total)) : 0);
            items.add(item);
        }
        return items;
    }

    private SysUser requireCurrentUser() {
        SysUser user = sysUserMapper.selectById(SecurityUtils.currentUserId());
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }
}