package com.duan.clouddrive.service;

/**
 * 认证代次服务（技术债 TD1）：
 * 登录时把 token_version 写入 JWT 的 tv 声明；校验时与当前值比对。
 * 改密、禁用、重置密码后调用 {@link #bump(Long)}，旧 Token 立即失效。
 */
public interface TokenVersionService {

    /** 返回当前认证代次；用户不存在返回 -1。 */
    int currentVersion(Long userId);

    /** 使指定用户的全部已签发 Token 失效（改密/禁用/重置密码时调用）。 */
    void bump(Long userId);
}
