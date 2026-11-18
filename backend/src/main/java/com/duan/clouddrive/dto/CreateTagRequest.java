package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 新建标签请求（C5）。 */
@Data
@Schema(description = "新建标签请求")
public class CreateTagRequest {

    @NotBlank(message = "标签名称不能为空")
    @Size(max = 32, message = "标签名称不能超过 32 个字符")
    @Schema(description = "标签名称，1-32 个字符", example = "学习资料")
    private String name;

    @Size(max = 16, message = "标签颜色不能超过 16 个字符")
    @Schema(description = "颜色值（可选，如 #409EFF）", example = "#409EFF")
    private String color;
}
