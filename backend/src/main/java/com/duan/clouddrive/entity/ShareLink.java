package com.duan.clouddrive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享链接（share_link）。
 */
@Data
@TableName("share_link")
public class ShareLink {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 1 文件 / 2 文件夹 */
    private Integer targetType;
    private Long targetId;
    /** 8 位随机分享码 */
    private String shareCode;
    /** BCrypt 提取码，null 表示公开 */
    private String extractCode;
    /** PREVIEW / DOWNLOAD / UPLOAD */
    private String permission;
    /** 过期时间，null 表示永久 */
    private LocalDateTime expireTime;
    /** 0 表示不限 */
    private Integer maxDownloads;
    private Integer downloadCount;
    private Integer visitCount;
    /** 1 有效 0 已取消 2 已过期 */
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;
}