package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 管理端启用/禁用用户请求。 */
@Data
public class AdminUserStatusRequest {

    @Schema(description = "用户状态：1 正常，0 禁用", example = "0")
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能是 0 或 1")
    @Max(value = 1, message = "状态只能是 0 或 1")
    private Integer status;
}
