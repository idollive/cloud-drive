package com.duan.clouddrive.vo;

import lombok.Data;

/** 管理端全站统计。 */
@Data
public class AdminStatsVO {

    /** 未删除用户数 */
    private Long userCount;
    /** 未删除文件数 */
    private Long fileCount;
    /** 文件占用总字节数 */
    private Long fileSizeTotal;
    /** 未删除分享总数 */
    private Long shareCount;
    /** 有效分享数（status = 1 且未过期） */
    private Long activeShareCount;
    /** 全站下载总次数 */
    private Long downloadCountTotal;
    /** 操作日志总数 */
    private Long logCount;
}
