package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.ShareLink;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 分享视图对象（我的分享列表/创建返回）。
 */
@Data
public class ShareVO {

    private Long id;
    private String shareCode;
    private String shareUrl;
    private Integer targetType;
    private Long targetId;
    private String fileName;
    private Long fileSize;
    private String permission;
    private Boolean hasExtractCode;
    private LocalDateTime expireTime;
    private Integer maxDownloads;
    private Integer downloadCount;
    private Integer visitCount;
    /** 状态：1=有效，0=已取消，2=已过期（有效期已过时动态计算） */
    private Integer status;
    private LocalDateTime createTime;

    public static ShareVO from(ShareLink link, String fileName, Long fileSize, String shareUrl) {
        ShareVO vo = new ShareVO();
        vo.setId(link.getId());
        vo.setShareCode(link.getShareCode());
        vo.setShareUrl(shareUrl);
        vo.setTargetType(link.getTargetType());
        vo.setTargetId(link.getTargetId());
        vo.setFileName(fileName);
        vo.setFileSize(fileSize);
        vo.setPermission(link.getPermission());
        vo.setHasExtractCode(link.getExtractCode() != null);
        vo.setExpireTime(link.getExpireTime());
        vo.setMaxDownloads(link.getMaxDownloads());
        vo.setDownloadCount(link.getDownloadCount());
        vo.setVisitCount(link.getVisitCount());
        vo.setStatus(resolveStatus(link));
        vo.setCreateTime(link.getCreateTime());
        return vo;
    }

    private static Integer resolveStatus(ShareLink link) {
        Integer status = link.getStatus();
        if (Objects.equals(status, 1) && link.getExpireTime() != null
                && !link.getExpireTime().isAfter(LocalDateTime.now())) {
            return 2;
        }
        return status;
    }
}
