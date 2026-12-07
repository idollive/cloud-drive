package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 编辑锁令牌请求（续租/关闭）。 */
@Data
public class LockTokenRequest {
    @NotBlank(message = "lockToken 不能为空")
    private String lockToken;
}
