package com.duan.clouddrive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** H3：在线预览信息（inline 签名 URL）。 */
@Data
@Schema(description = "在线预览信息")
public class FilePreviewVO {

    @Schema(description = "inline 签名 URL")
    private String url;

    @Schema(description = "文件名")
    private String name;

    @Schema(description = "MIME 类型")
    private String mimeType;

    @Schema(description = "URL 有效期（秒）")
    private int expireSeconds;

    @Schema(description = "前端是否可直接预览（图片/PDF/视频/音频/文本）")
    private boolean previewable;

    public static FilePreviewVO of(String url, String name, String mimeType, int expireSeconds, boolean previewable) {
        FilePreviewVO vo = new FilePreviewVO();
        vo.url = url;
        vo.name = name;
        vo.mimeType = mimeType;
        vo.expireSeconds = expireSeconds;
        vo.previewable = previewable;
        return vo;
    }
}