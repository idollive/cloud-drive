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

    /** 认证代次缓存：auth:token-version:{userId}（TD1） */
    public static final String USER_TOKEN_VERSION = "auth:token-version:";

    /** 分享访问票据：share:ticket:{token} -> shareId（C2） */
    public static final String SHARE_TICKET = "share:ticket:";

    /** 提取码校验失败计数：share:verify-fail:{shareCode}:{ip}（C2） */
    public static final String SHARE_VERIFY_FAIL = "share:verify-fail:";

    /** 提取码锁：share:verify-lock:{shareCode}:{ip}（C2） */
    public static final String SHARE_VERIFY_LOCK = "share:verify-lock:";

    /** 公开接口限流：share:rate:{action}:{ip}（C2） */
    public static final String SHARE_RATE = "share:rate:";

    private RedisKeys() {
    }
}
