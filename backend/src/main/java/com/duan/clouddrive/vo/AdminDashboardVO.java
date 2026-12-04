package com.duan.clouddrive.vo;

import lombok.Data;

import java.util.List;

/**
 * 管理端数据可视化聚合视图（docs/15 ADM-01~25 中数据可用子集的统一返回）。
 * <p>所有数值均为只读快照；口径见 docs/15 §1.3 过渡口径：
 * 已用容量不含回收站与历史版本；访问时间以 update_time 近似；不提供物理容量与失败登录。</p>
 */
@Data
public class AdminDashboardVO {

    private Kpi kpi;
    /** 近 30 天上传趋势（按合并完成时间 update_time 归属）。 */
    private List<TrendPoint> uploadTrend;
    /** 近 30 天分享下载成功趋势。 */
    private List<TrendPoint> downloadTrend;
    /** 文件类型占用构成（按逻辑容量）。 */
    private List<Slice> typeDistribution;
    /** 目录子树占用 TOP10 + 其他。 */
    private List<RankItem> topFolders;
    /** 单文件占用 TOP10。 */
    private List<RankItem> topFiles;
    /** 文件大小分布（5 档）。 */
    private List<Bucket> sizeDistribution;
    /** 分享状态构成。 */
    private List<Slice> shareStatus;
    /** 近 7 天下载次数 TOP10 分享。 */
    private List<RankItem> topShares;
    /** 疑似批量抓取（10 分钟窗口）。 */
    private List<AnomalyItem> anomalies;
    /** 每个账号的已用 / 回收站 / 配额。 */
    private List<UserUsage> userUsage;
    /** 回收站概览。 */
    private Recycle recycle;

    @Data
    public static class Kpi {
        private long userCount;
        private long disabledUserCount;
        private long fileCount;
        private long folderCount;
        private long fileSizeTotal;
        private long shareCount;
        private long activeShareCount;
        private long downloadCountTotal;
        private long todayUploadCount;
        private long todayUploadSize;
    }

    @Data
    public static class TrendPoint {
        /** yyyy-MM-dd */
        private String date;
        private long count;
        private long sizeBytes;
    }

    @Data
    public static class Slice {
        private String key;
        private String label;
        private long count;
        private long sizeBytes;
        /** 0-100，保留 1 位小数。 */
        private double ratio;
    }

    @Data
    public static class RankItem {
        private Long id;
        private String label;
        private String detail;
        private long sizeBytes;
        private long count;
    }

    @Data
    public static class Bucket {
        private String label;
        private long count;
        private long sizeBytes;
    }

    @Data
    public static class AnomalyItem {
        private String ip;
        private Long shareId;
        private String shareCode;
        private long hits;
        private String lastTime;
        /** download / verify-fail */
        private String reason;
    }

    @Data
    public static class UserUsage {
        private Long userId;
        private String username;
        private long usedBytes;
        private long recycleBytes;
        private long quotaBytes;
        /** 0-100；配额为 0 表示不限，比例也置 0。 */
        private double ratio;
    }

    @Data
    public static class Recycle {
        private long count;
        private long sizeBytes;
        private int retentionDays;
    }
}