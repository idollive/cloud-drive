package com.duan.clouddrive.security;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 认证通过后的当前登录用户（保存在 SecurityContext 中）。
 */
@Data
@AllArgsConstructor
public class LoginUser {

    private Long id;
    private String username;
    private String nickname;
    private String role;
    /** 当前 Token 的 jti，登出时用于写黑名单 */
    private String jti;
    /** Token 中携带的认证代次 */
    private Integer tokenVersion;
}
