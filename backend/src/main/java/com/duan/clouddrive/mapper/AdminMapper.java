package com.duan.clouddrive.mapper;

import com.duan.clouddrive.vo.AdminFileVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 管理端统计聚合查询（只读）：跨表 COUNT/SUM/GROUP BY 无法用 BaseMapper 单表封装，故独立 Mapper。
 * 全部手写 SQL 显式带 is_deleted = 0，避免逻辑删除数据污染统计口径。
 */
@Mapper
public interface AdminMapper {

    /** 未删除用户总数。 */
    @Select("SELECT COUNT(*) FROM sys_user WHERE is_deleted = 0")
    long countUsers();

    /** 未删除文件总数。 */
    @Select("SELECT COUNT(*) FROM file_info WHERE is_deleted = 0")
    long countFiles();

    /** 未删除文件占用总字节数。 */
    @Select("SELECT COALESCE(SUM(size), 0) FROM file_info WHERE is_deleted = 0")
    long sumFileSize();

    /** 未删除分享总数。 */
    @Select("SELECT COUNT(*) FROM share_link WHERE is_deleted = 0")
    long countShares();

    /** 有效分享数：status = 1 且未过期（expire_time 为空表示永久）。 */
    @Select("SELECT COUNT(*) FROM share_link WHERE is_deleted = 0 AND status = 1 "
            + "AND (expire_time IS NULL OR expire_time > NOW())")
    long countActiveShares();

    /** 全站下载总次数。 */
    @Select("SELECT COALESCE(SUM(download_count), 0) FROM share_link WHERE is_deleted = 0")
    long sumDownloadCount();

    /** 操作日志总数（operation_log 无逻辑删除）。 */
    @Select("SELECT COUNT(*) FROM operation_log")
    long countOperationLogs();

    // ---------- 数据可视化聚合（docs/15） ----------

    /** 用户规模：总数 + 禁用数。 */
    @Select("SELECT COUNT(*) AS user_count, "
            + "COALESCE(SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END), 0) AS disabled_count "
            + "FROM sys_user WHERE is_deleted = 0")
    Map<String, Object> userKpi();

    /** 目录总数。 */
    @Select("SELECT COUNT(*) FROM folder WHERE is_deleted = 0")
    long countFolders();

    /** 文件规模：数量 + 逻辑占用。 */
    @Select("SELECT COUNT(*) AS file_count, COALESCE(SUM(size), 0) AS size_total "
            + "FROM file_info WHERE is_deleted = 0")
    Map<String, Object> fileKpi();

    /** 分享规模：总数 + 有效数 + 累计下载次数。 */
    @Select("SELECT COUNT(*) AS share_count, "
            + "COALESCE(SUM(CASE WHEN status = 1 AND (expire_time IS NULL OR expire_time > NOW()) THEN 1 ELSE 0 END), 0) AS active_count, "
            + "COALESCE(SUM(download_count), 0) AS download_total "
            + "FROM share_link WHERE is_deleted = 0")
    Map<String, Object> shareKpi();

    /** 当日上传：按合并完成时间（update_time）归属。 */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(file_size), 0) AS size_bytes FROM upload_task "
            + "WHERE status = 1 AND update_time >= CURDATE() AND update_time < CURDATE() + INTERVAL 1 DAY")
    Map<String, Object> todayUpload();

    /** 近 30 天每日上传（按合并完成时间）。 */
    @Select("SELECT DATE(update_time) AS day, COUNT(*) AS cnt, COALESCE(SUM(file_size), 0) AS size_bytes "
            + "FROM upload_task WHERE status = 1 AND update_time >= CURDATE() - INTERVAL 29 DAY "
            + "GROUP BY DATE(update_time) ORDER BY day")
    List<Map<String, Object>> uploadTrend30();

    /** 近 30 天每日分享下载成功次数。 */
    @Select("SELECT DATE(create_time) AS day, COUNT(*) AS cnt FROM share_access_log "
            + "WHERE action = 'DOWNLOAD' AND success = 1 AND create_time >= CURDATE() - INTERVAL 29 DAY "
            + "GROUP BY DATE(create_time) ORDER BY day")
    List<Map<String, Object>> downloadTrend30();

    /** 全站文件类型构成（按扩展名归类）。 */
    @Select("SELECT CASE "
            + "WHEN ext IN ('jpg','jpeg','png','gif','webp','bmp','svg','heic') THEN '图片' "
            + "WHEN ext IN ('mp4','mov','avi','mkv','webm','flv','wmv') THEN '视频' "
            + "WHEN ext IN ('mp3','wav','flac','aac','ogg','m4a') THEN '音频' "
            + "WHEN ext IN ('pdf','doc','docx','xls','xlsx','ppt','pptx','txt','md','csv','json','xml','html','htm','rtf') THEN '文档' "
            + "WHEN ext IN ('zip','rar','7z','tar','gz','bz2','xz') THEN '压缩包' "
            + "WHEN ext IN ('exe','msi','dmg','pkg','apk','deb','rpm') THEN '程序' "
            + "ELSE '其他' END AS type_name, COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes "
            + "FROM file_info WHERE is_deleted = 0 GROUP BY type_name ORDER BY size_bytes DESC")
    List<Map<String, Object>> typeDistributionAll();

    /** 每个目录的直属文件聚合，用于 Java 侧汇总子树占用。 */
    @Select("SELECT folder_id AS folder_id, COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes "
            + "FROM file_info WHERE is_deleted = 0 GROUP BY folder_id")
    List<Map<String, Object>> fileAggByFolder();

    /** 全部未删除目录（含父级与路径）。 */
    @Select("SELECT id, parent_id, name, path FROM folder WHERE is_deleted = 0")
    List<Map<String, Object>> allFolders();

    /** 单文件占用 TOP10。 */
    @Select("SELECT f.id AS id, f.name AS name, f.size AS size_bytes, f.create_time AS create_time, "
            + "u.username AS username FROM file_info f LEFT JOIN sys_user u ON u.id = f.user_id "
            + "WHERE f.is_deleted = 0 ORDER BY f.size DESC LIMIT 10")
    List<Map<String, Object>> topFiles();

    /** 文件大小分布（5 档，左闭右开）。bucket 返回 0-4。 */
    @Select("SELECT CASE WHEN size < 1048576 THEN 0 WHEN size < 10485760 THEN 1 "
            + "WHEN size < 104857600 THEN 2 WHEN size < 1073741824 THEN 3 ELSE 4 END AS bucket, "
            + "COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes "
            + "FROM file_info WHERE is_deleted = 0 GROUP BY bucket")
    List<Map<String, Object>> sizeBuckets();

    /** 分享状态构成。 */
    @Select("SELECT CASE "
            + "WHEN status = 0 THEN 'cancelled' "
            + "WHEN status = 2 OR (expire_time IS NOT NULL AND expire_time <= NOW()) THEN 'expired' "
            + "WHEN max_downloads > 0 AND download_count >= max_downloads THEN 'exhausted' "
            + "WHEN expire_time IS NOT NULL AND expire_time <= DATE_ADD(NOW(), INTERVAL 3 DAY) THEN 'expiring' "
            + "ELSE 'active' END AS state, COUNT(*) AS cnt "
            + "FROM share_link WHERE is_deleted = 0 GROUP BY state")
    List<Map<String, Object>> shareStatusAll();

    /** 近 7 天下载次数 TOP10 分享。 */
    @Select("SELECT s.id AS id, s.share_code AS share_code, u.username AS username, COUNT(*) AS cnt "
            + "FROM share_access_log l JOIN share_link s ON s.id = l.share_id "
            + "LEFT JOIN sys_user u ON u.id = s.user_id "
            + "WHERE l.action = 'DOWNLOAD' AND l.success = 1 AND l.create_time >= NOW() - INTERVAL 7 DAY "
            + "GROUP BY s.id, s.share_code, u.username ORDER BY cnt DESC LIMIT 10")
    List<Map<String, Object>> topShares7d();

    /** 近 7 天访问日志（用于 10 分钟窗口异常识别）。 */
    @Select("SELECT l.share_id AS share_id, l.visitor_ip AS visitor_ip, l.action AS action, "
            + "l.success AS success, l.detail AS detail, l.create_time AS create_time, "
            + "s.share_code AS share_code FROM share_access_log l "
            + "LEFT JOIN share_link s ON s.id = l.share_id "
            + "WHERE l.create_time >= NOW() - INTERVAL 7 DAY "
            + "ORDER BY l.share_id, l.visitor_ip, l.create_time")
    List<Map<String, Object>> recentAccessLogs();

    /** 每个账号的已用（未删除文件）与回收站（保留期内）占用。 */
    @Select("SELECT u.id AS user_id, u.username AS username, u.quota_bytes AS quota_bytes, "
            + "COALESCE(SUM(CASE WHEN f.is_deleted = 0 THEN f.size ELSE 0 END), 0) AS used_bytes, "
            + "COALESCE(SUM(CASE WHEN f.is_deleted = 1 AND f.deleted_time >= #{cutoff} THEN f.size ELSE 0 END), 0) AS recycle_bytes "
            + "FROM sys_user u LEFT JOIN file_info f ON f.user_id = u.id "
            + "WHERE u.is_deleted = 0 GROUP BY u.id, u.username, u.quota_bytes ORDER BY used_bytes DESC")
    List<Map<String, Object>> userUsage(@Param("cutoff") LocalDateTime cutoff);

    /** 全站回收站概览（文件 + 文件夹，保留期内）。 */
    @Select("SELECT "
            + "(SELECT COUNT(*) FROM file_info WHERE is_deleted = 1 AND deleted_time >= #{cutoff}) "
            + "+ (SELECT COUNT(*) FROM folder WHERE is_deleted = 1 AND deleted_time >= #{cutoff}) AS cnt, "
            + "COALESCE((SELECT SUM(size) FROM file_info WHERE is_deleted = 1 AND deleted_time >= #{cutoff}), 0) AS size_bytes")
    Map<String, Object> recycleSummary(@Param("cutoff") LocalDateTime cutoff);

    /** 全站文件下钻：按类型组 / 大小 / 目录 / 关键词筛选，按大小降序。 */
    @Select("<script>"
            + "SELECT f.id AS id, f.name AS name, f.size AS size, f.folder_id AS folder_id, "
            + "f.ext AS ext, f.create_time AS create_time, u.username AS username "
            + "FROM file_info f LEFT JOIN sys_user u ON u.id = f.user_id "
            + "WHERE f.is_deleted = 0 "
            + "<if test='keyword != null and keyword != \"\"'> AND f.name LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "<if test='folderId != null'> AND f.folder_id = #{folderId} </if>"
            + "<if test='sizeMin != null'> AND f.size &gt;= #{sizeMin} </if>"
            + "<if test='sizeMax != null'> AND f.size &lt;= #{sizeMax} </if>"
            + "<if test='exts != null and exts.size() > 0'> AND LOWER(f.ext) IN "
            + "<foreach collection='exts' item='ext' open='(' separator=',' close=')'>#{ext}</foreach></if>"
            + "<if test='excludeExts != null and excludeExts.size() > 0'> AND (f.ext IS NULL OR LOWER(f.ext) NOT IN "
            + "<foreach collection='excludeExts' item='ext' open='(' separator=',' close=')'>#{ext}</foreach>)</if>"
            + "<if test='exts != null and exts.isEmpty()'> AND 1 = 0 </if>"
            + "ORDER BY f.size DESC, f.id DESC LIMIT #{limit}"
            + "</script>")
    List<AdminFileVO> searchFiles(@Param("keyword") String keyword,
                                  @Param("folderId") Long folderId,
                                  @Param("sizeMin") Long sizeMin,
                                  @Param("sizeMax") Long sizeMax,
                                  @Param("exts") List<String> exts,
                                  @Param("excludeExts") List<String> excludeExts,
                                  @Param("limit") int limit);
}
