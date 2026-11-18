package com.duan.clouddrive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享访问日志（share_access_log）。
 */
@Data
@TableName("share_access_log")
public class ShareAccessLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long shareId;
    private String visitorIp;
    private String userAgent;
    /** VIEW / DOWNLOAD / UPLOAD */
    private String action;
    /** 1 成功 0 失败 */
    private Integer success;
    private String detail;
    private LocalDateTime createTime;
}