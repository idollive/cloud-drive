package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 创建分享请求。
 */
@Data
@Schema(description = "创建分享请求")
public class CreateShareRequest {

    /** 分享目标类型：1=文件，2=文件夹 */
    @Schema(description = "分享目标类型：1=文件，2=文件夹", example = "1")
    @NotNull(message = "分享目标类型不能为空")
    @Min(value = 1, message = "分享目标类型不合法")
    @Max(value = 2, message = "分享目标类型不合法")
    private Integer targetType;

    /** 分享目标 ID（文件 ID 或文件夹 ID） */
    @Schema(description = "分享目标 ID（文件 ID 或文件夹 ID）", example = "12")
    @NotNull(message = "分享目标不能为空")
    private Long targetId;

    /** 分享权限：PREVIEW=仅预览，DOWNLOAD=可下载，UPLOAD=可上传（仅文件夹） */
    @Schema(description = "分享权限：PREVIEW / DOWNLOAD / UPLOAD", example = "DOWNLOAD")
    @NotBlank(message = "分享权限不能为空")
    private String permission;

    /** 提取码（可选，4 位数字） */
    @Schema(description = "提取码（可选，4 位数字）", example = "2468")
    private String extractCode;

    /** 有效天数（可选，为空表示永久有效；上限见 app.share.max-expire-days） */
    @Schema(description = "有效天数（1~app.share.max-expire-days，省略表示永久有效）", example = "7")
    @Min(value = 1, message = "有效期天数必须大于 0")
    private Integer expireDays;

    /** 下载次数上限（可选，0 或为空表示不限） */
    @Schema(description = "下载次数上限（0 或省略表示不限）", example = "0")
    @Min(value = 0, message = "下载次数上限不能为负数")
    private Integer maxDownloads;
}
