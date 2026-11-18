package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.ShareLink;
import lombok.Data;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/** 管理端分享列表项。 */
@Data
public class AdminShareVO {

    private Long id;
    private String shareCode;
    /** 公开分享链接（由 app.share.public-base-url 拼接） */
    private String shareUrl;
    private Long userId;
    /** 分享者用户名（批量回填，用户被删除时为 null） */
    private String username;
    /** 1 文件 2 文件夹 */
    private Integer targetType;
    private Long targetId;
    /** 文件分享时为文件大小，文件夹分享为 null */
    private Long fileSize;
    /** PREVIEW / DOWNLOAD / UPLOAD */
    private String permission;
    /** 是否设置了提取码 */
    private Boolean hasExtractCode;
    private LocalDateTime expireTime;
    /** 1 有效 0 已取消 2 已过期（有效期已过的有效分享在此处归一为 2） */
    private Integer status;
    private Integer visitCount;
    private Integer downloadCount;
    private LocalDateTime createTime;

    public static AdminShareVO from(ShareLink share, String username, String shareUrl, Long fileSize, LocalDateTime now) {
        AdminShareVO vo = new AdminShareVO();
        vo.setId(share.getId());
        vo.setShareCode(share.getShareCode());
        vo.setShareUrl(shareUrl);
        vo.setUserId(share.getUserId());
        vo.setUsername(username);
        vo.setTargetType(share.getTargetType());
        vo.setTargetId(share.getTargetId());
        vo.setFileSize(fileSize);
        vo.setPermission(share.getPermission());
        vo.setHasExtractCode(StringUtils.hasText(share.getExtractCode()));
        vo.setExpireTime(share.getExpireTime());
        Integer status = share.getStatus();
        if (Integer.valueOf(1).equals(status) && share.getExpireTime() != null
                && !share.getExpireTime().isAfter(now)) {
            status = 2;
        }
        vo.setStatus(status);
        vo.setVisitCount(share.getVisitCount());
        vo.setDownloadCount(share.getDownloadCount());
        vo.setCreateTime(share.getCreateTime());
        return vo;
    }
}
