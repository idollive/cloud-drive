package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 管理端重置用户密码请求。 */
@Data
public class AdminPasswordRequest {

    @Schema(description = "新密码，6-20 位", example = "newPass123")
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度需为 6-20 位")
    private String newPassword;
}
