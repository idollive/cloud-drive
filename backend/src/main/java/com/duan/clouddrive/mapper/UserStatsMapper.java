package com.duan.clouddrive.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 用户端「我的空间」聚合查询（只读）。所有 SQL 强制带 user_id，服务端保证不越界。
 */
@Mapper
public interface UserStatsMapper {

    /** 本人未删除文件：数量 + 逻辑占用。 */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes FROM file_info "
            + "WHERE user_id = #{userId} AND is_deleted = 0")
    Map<String, Object> userUsed(@Param("userId") Long userId);

    /** 本人回收站（文件 + 文件夹，保留期内）。 */
    @Select("SELECT "
            + "(SELECT COUNT(*) FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 AND deleted_time >= #{cutoff}) "
            + "+ (SELECT COUNT(*) FROM folder WHERE user_id = #{userId} AND is_deleted = 1 AND deleted_time >= #{cutoff}) AS cnt, "
            + "COALESCE((SELECT SUM(size) FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 AND deleted_time >= #{cutoff}), 0) AS size_bytes")
    Map<String, Object> userRecycle(@Param("userId") Long userId, @Param("cutoff") LocalDateTime cutoff);

    /** 本人回收站最早的删除时间（用于计算自动删除倒计时）。 */
    @Select("SELECT MIN(deleted_time) AS earliest FROM ("
            + "SELECT deleted_time FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 "
            + "UNION ALL SELECT deleted_time FROM folder WHERE user_id = #{userId} AND is_deleted = 1) t")
    Map<String, Object> earliestRecycle(@Param("userId") Long userId);

    /** 本人文件类型构成。 */
    @Select("SELECT CASE "
            + "WHEN ext IN ('jpg','jpeg','png','gif','webp','bmp','svg','heic') THEN '图片' "
            + "WHEN ext IN ('mp4','mov','avi','mkv','webm','flv','wmv') THEN '视频' "
            + "WHEN ext IN ('mp3','wav','flac','aac','ogg','m4a') THEN '音频' "
            + "WHEN ext IN ('pdf','doc','docx','xls','xlsx','ppt','pptx','txt','md','csv','json','xml','html','htm','rtf') THEN '文档' "
            + "WHEN ext IN ('zip','rar','7z','tar','gz','bz2','xz') THEN '压缩包' "
            + "WHEN ext IN ('exe','msi','dmg','pkg','apk','deb','rpm') THEN '程序' "
            + "ELSE '其他' END AS type_name, COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes "
            + "FROM file_info WHERE user_id = #{userId} AND is_deleted = 0 "
            + "GROUP BY type_name ORDER BY size_bytes DESC")
    List<Map<String, Object>> typeDistributionUser(@Param("userId") Long userId);

    /** 近 7 天每日上传（按合并完成时间）。 */
    @Select("SELECT DATE(update_time) AS day, COUNT(*) AS cnt, COALESCE(SUM(file_size), 0) AS size_bytes "
            + "FROM upload_task WHERE user_id = #{userId} AND status = 1 "
            + "AND update_time >= CURDATE() - INTERVAL 6 DAY "
            + "GROUP BY DATE(update_time) ORDER BY day")
    List<Map<String, Object>> uploadTrendUser(@Param("userId") Long userId);

    /** 近 7 天本人分享的查看 / 下载成功次数。 */
    @Select("SELECT DATE(l.create_time) AS day, "
            + "COALESCE(SUM(CASE WHEN l.action = 'VIEW' AND l.success = 1 THEN 1 ELSE 0 END), 0) AS views, "
            + "COALESCE(SUM(CASE WHEN l.action = 'DOWNLOAD' AND l.success = 1 THEN 1 ELSE 0 END), 0) AS downloads "
            + "FROM share_access_log l JOIN share_link s ON s.id = l.share_id "
            + "WHERE s.user_id = #{userId} AND l.create_time >= CURDATE() - INTERVAL 6 DAY "
            + "GROUP BY DATE(l.create_time) ORDER BY day")
    List<Map<String, Object>> shareTrendUser(@Param("userId") Long userId);

    /** 最近 20 条操作。 */
    @Select("SELECT id, module, action, detail, create_time FROM operation_log "
            + "WHERE user_id = #{userId} ORDER BY create_time DESC, id DESC LIMIT 20")
    List<Map<String, Object>> activities(@Param("userId") Long userId);

    /** 本人分享状态构成。 */
    @Select("SELECT CASE "
            + "WHEN status = 0 THEN 'cancelled' "
            + "WHEN status = 2 OR (expire_time IS NOT NULL AND expire_time <= NOW()) THEN 'expired' "
            + "WHEN max_downloads > 0 AND download_count >= max_downloads THEN 'exhausted' "
            + "WHEN expire_time IS NOT NULL AND expire_time <= DATE_ADD(NOW(), INTERVAL 3 DAY) THEN 'expiring' "
            + "ELSE 'active' END AS state, COUNT(*) AS cnt "
            + "FROM share_link WHERE user_id = #{userId} AND is_deleted = 0 GROUP BY state")
    List<Map<String, Object>> shareStatusUser(@Param("userId") Long userId);

    /** 大文件且 180 天未修改（v1 以 update_time 近似最近访问）。 */
    @Select("SELECT COUNT(*) AS cnt, COALESCE(SUM(size), 0) AS size_bytes FROM file_info "
            + "WHERE user_id = #{userId} AND is_deleted = 0 AND size > 1073741824 "
            + "AND update_time < NOW() - INTERVAL 180 DAY")
    Map<String, Object> staleLargeFiles(@Param("userId") Long userId);

    /** 进行中的上传任务（24 小时内有效）。 */
    @Select("SELECT upload_id, file_name, file_size, status, expire_time, uploaded_chunks, total_chunks "
            + "FROM upload_task WHERE user_id = #{userId} AND status = 0 AND expire_time > NOW() "
            + "ORDER BY create_time DESC LIMIT 10")
    List<Map<String, Object>> activeUploads(@Param("userId") Long userId);

    /** 近 7 天失败 / 过期的上传任务。 */
    @Select("SELECT upload_id, file_name, file_size, status, expire_time, uploaded_chunks, total_chunks "
            + "FROM upload_task WHERE user_id = #{userId} AND status = 2 "
            + "AND create_time >= NOW() - INTERVAL 7 DAY ORDER BY create_time DESC LIMIT 10")
    List<Map<String, Object>> failedUploads(@Param("userId") Long userId);

    /** 本人配额。 */
    @Select("SELECT quota_bytes FROM sys_user WHERE id = #{userId} AND is_deleted = 0")
    Map<String, Object> userQuota(@Param("userId") Long userId);
}