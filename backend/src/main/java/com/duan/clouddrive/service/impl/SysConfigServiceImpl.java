package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.SysConfig;
import com.duan.clouddrive.mapper.SysConfigMapper;
import com.duan.clouddrive.service.SysConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * {@link SysConfigService} 实现：读取 sys_config 并做 60 秒本地缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysConfigServiceImpl implements SysConfigService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final SysConfigMapper sysConfigMapper;
    private final AppProperties appProperties;

    private volatile Map<String, String> cache;
    private volatile long expireAt;

    @Override
    public boolean registerEnabled() {
        return !"false".equalsIgnoreCase(get(KEY_REGISTER_ENABLED, "true").trim());
    }

    @Override
    public long defaultQuotaBytes() {
        return parseLong(get(KEY_DEFAULT_QUOTA_BYTES, null), appProperties.getQuota().getDefaultBytes());
    }

    @Override
    public long maxFileSize() {
        return parseLong(get(KEY_MAX_FILE_SIZE, null), appProperties.getQuota().getMaxFileSize());
    }

    @Override
    public int recycleRetentionDays() {
        return (int) parseLong(get(KEY_RECYCLE_RETENTION_DAYS, null), 30L);
    }

    @Override
    public void invalidate() {
        cache = null;
        expireAt = 0L;
    }

    private String get(String key, String defaultValue) {
        String value = currentSnapshot().get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private Map<String, String> currentSnapshot() {
        Map<String, String> snapshot = cache;
        if (snapshot != null && System.currentTimeMillis() < expireAt) {
            return snapshot;
        }
        try {
            Map<String, String> loaded = new HashMap<>();
            for (SysConfig config : sysConfigMapper.selectList(null)) {
                if (config.getConfigKey() != null) {
                    loaded.put(config.getConfigKey(), config.getConfigValue());
                }
            }
            cache = loaded;
            expireAt = System.currentTimeMillis() + CACHE_TTL.toMillis();
            return loaded;
        } catch (RuntimeException e) {
            log.warn("读取系统配置失败，使用默认值: {}", e.getMessage());
            return snapshot == null ? Map.of() : snapshot;
        }
    }

    private static long parseLong(String value, long defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            long parsed = Long.parseLong(value.trim());
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
