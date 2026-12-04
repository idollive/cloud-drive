package com.duan.clouddrive.vo;

import lombok.Data;

import java.util.List;

/**
 * 用户端「我的空间」概览（docs/15 USR-01~13 中数据可用子集）。
 * <p>容量口径：已用=本人未删除文件；回收站=本人已删除且在保留期内；不含历史版本。
 * 「很久没打开」在 v1 以 update_time 近似，并在前端图注中标明。</p>
 */
@Data
public class UserOverviewVO {

    private long usedBytes;
    private long quotaBytes;
    private long recycleCount;
    private long recycleBytes;
    private int retentionDays;
    /** 最早一条回收站记录还有多少天自动删除（0 表示已到期）。 */
    private int earliestRecycleDays;

    private List<Slice> typeDistribution;
    /** 近 7 天上传。 */
    private List<TrendPoint> uploadTrend;
    /** 近 7 天分享查看 / 下载。 */
    private List<ShareTrendPoint> shareTrend;
    /** 最近 20 条操作。 */
    private List<ActivityItem> activities;
    /** 本人分享状态构成。 */
    private List<Slice> shareStatus;
    /** 可释放空间建议。 */
    private List<Recommendation> recommendations;
    /** 进行中的上传任务。 */
    private List<UploadItem> activeUploads;
    /** 近 7 天失败 / 过期的上传任务。 */
    private List<UploadItem> failedUploads;

    @Data
    public static class Slice {
        private String key;
        private String label;
        private long count;
        private long sizeBytes;
        private double ratio;
    }

    @Data
    public static class TrendPoint {
        private String date;
        private long count;
        private long sizeBytes;
    }

    @Data
    public static class ShareTrendPoint {
        private String date;
        private long views;
        private long downloads;
    }

    @Data
    public static class ActivityItem {
        private Long id;
        private String module;
        private String action;
        private String detail;
        private String time;
    }

    @Data
    public static class Recommendation {
        /** stale-large / recycle */
        private String type;
        private String title;
        private String detail;
        private long count;
        private long releaseBytes;
        private String hint;
    }

    @Data
    public static class UploadItem {
        private String uploadId;
        private String fileName;
        private long fileSize;
        private int status;
        private String expireTime;
        private int progress;
    }
}