package com.duan.clouddrive.common;

/**
 * Redis 键常量，集中管理避免散落硬编码。
 */
public final class RedisKeys {

    /** 退出登录后的 Token 黑名单：auth:blacklist:{jti} */
    public static final String TOKEN_BLACKLIST = "auth:blacklist:";

    /** 登录失败计数：auth:fail:{username}:{ip} */
    public static final String LOGIN_FAIL = "auth:fail:";

    /** 上传会话：upload:session:{uploadId}（预留，M4 使用） */
    public static final String UPLOAD_SESSION = "upload:session:";

    private RedisKeys() {
    }
}
