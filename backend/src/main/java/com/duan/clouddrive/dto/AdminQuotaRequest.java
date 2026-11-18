package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 管理端调整用户配额请求。 */
@Data
public class AdminQuotaRequest {

    @Schema(description = "总配额（字节），不能为负且不能小于已用空间", example = "10737418240")
    @NotNull(message = "配额不能为空")
    @Min(value = 0, message = "配额不能为负数")
    private Long quotaBytes;
}
