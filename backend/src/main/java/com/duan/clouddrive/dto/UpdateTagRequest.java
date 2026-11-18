package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 编辑标签请求（C5），字段均可选，传 null 表示不修改。 */
@Data
@Schema(description = "编辑标签请求")
public class UpdateTagRequest {

    @Size(max = 32, message = "标签名称不能超过 32 个字符")
    @Schema(description = "新标签名称（可选）", example = "工作资料")
    private String name;

    @Size(max = 16, message = "标签颜色不能超过 16 个字符")
    @Schema(description = "新颜色值（可选）", example = "#67C23A")
    private String color;
}
