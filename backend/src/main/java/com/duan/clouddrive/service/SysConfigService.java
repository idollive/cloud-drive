package com.duan.clouddrive.service;

/**
 * 系统配置读取服务：让管理端修改的 sys_config 真正生效（阶段 C 审查修复）。
 *
 * <p>采用 60 秒本地缓存；管理端更新配置后调用 {@link #invalidate()} 立即失效。
 * 数据库不可用时回退到 application.yml 的默认值，保证主流程可用。</p>
 */
public interface SysConfigService {

    String KEY_REGISTER_ENABLED = "register_enabled";
    String KEY_DEFAULT_QUOTA_BYTES = "default_quota_bytes";
    String KEY_MAX_FILE_SIZE = "max_file_size";
    String KEY_RECYCLE_RETENTION_DAYS = "recycle_retention_days";

    /** 注册开关，默认开启。 */
    boolean registerEnabled();

    /** 新用户默认配额（字节），缺省回退 app.quota.default-bytes。 */
    long defaultQuotaBytes();

    /** 单文件大小上限（字节），缺省回退 app.quota.max-file-size。 */
    long maxFileSize();

    /** 回收站保留天数（当前仅管理端配置项，清理定时任务在阶段 D 实现）。 */
    int recycleRetentionDays();

    /** 管理端更新配置后调用，使下一次读取立即回源。 */
    void invalidate();
}
