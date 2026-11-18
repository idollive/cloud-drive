package com.duan.clouddrive.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 管理端统计聚合查询（只读）：跨表 COUNT/SUM 无法用 BaseMapper 单表封装，故独立 Mapper。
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
}
