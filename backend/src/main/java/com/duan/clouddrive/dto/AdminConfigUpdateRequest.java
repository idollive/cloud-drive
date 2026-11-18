package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 管理端批量更新配置的单项：仅允许更新已存在的 config_key。 */
@Data
public class AdminConfigUpdateRequest {

    @Schema(description = "配置键（必须已存在）", example = "register_enabled")
    @NotBlank(message = "配置键不能为空")
    private String configKey;

    @Schema(description = "配置值", example = "false")
    @NotNull(message = "配置值不能为空")
    private String configValue;
}
