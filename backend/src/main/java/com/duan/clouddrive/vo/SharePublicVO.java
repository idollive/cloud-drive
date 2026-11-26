package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.ShareLink;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公开分享元数据（免登录访问，不含提取码等敏感字段）。
 */
@Data
public class SharePublicVO {

    private String shareCode;
    private Integer targetType;
    private String fileName;
    private Long fileSize;
    private String ownerNickname;
    private String permission;
    private Boolean needExtractCode;
    private LocalDateTime expireTime;

    public static SharePublicVO from(ShareLink link, String fileName, Long fileSize, String ownerNickname) {
        SharePublicVO vo = new SharePublicVO();
        vo.setShareCode(link.getShareCode());
        vo.setTargetType(link.getTargetType());
        vo.setFileName(fileName);
        vo.setFileSize(fileSize);
        vo.setOwnerNickname(ownerNickname);
        vo.setPermission(link.getPermission());
        vo.setNeedExtractCode(link.getExtractCode() != null);
        vo.setExpireTime(link.getExpireTime());
        return vo;
    }

    /** 提取码验证前的最小公开信息，避免泄露目标名称、大小、权限与有效期。 */
    public static SharePublicVO restricted(String ownerNickname) {
        SharePublicVO vo = new SharePublicVO();
        vo.setOwnerNickname(ownerNickname);
        vo.setNeedExtractCode(true);
        return vo;
    }
}
