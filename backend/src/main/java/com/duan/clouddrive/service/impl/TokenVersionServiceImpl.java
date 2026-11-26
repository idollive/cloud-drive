package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.RedisKeys;
import com.duan.clouddrive.mapper.TokenVersionMapper;
import com.duan.clouddrive.service.TokenVersionService;
import com.duan.clouddrive.security.RedisFailurePolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * {@link TokenVersionService} 实现。
 *
 * <p>缓存策略（阶段 C 审查修复）：读缺失时用 SET NX 回填，若键已存在则重新读取最新值，
 * 避免「读到旧值后回写缓存」把 bump 后的新版本覆盖回旧值；bump 后直接把新版本写入缓存。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenVersionServiceImpl implements TokenVersionService {

    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    private final TokenVersionMapper tokenVersionMapper;
    private final StringRedisTemplate redisTemplate;
    private final RedisFailurePolicy redisFailurePolicy;

    @Override
    public int currentVersion(Long userId) {
        String key = RedisKeys.USER_TOKEN_VERSION + userId;
        try {
            String cached = redisTemplate.opsForValue().get(key);
            Integer parsed = parse(cached);
            if (parsed != null) {
                return parsed;
            }
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("token-version-read", e, null);
        }
        Integer version = tokenVersionMapper.selectVersion(userId);
        if (version == null) {
            return -1;
        }
        try {
            Boolean absent = redisTemplate.opsForValue().setIfAbsent(key, String.valueOf(version), CACHE_TTL);
            if (!Boolean.TRUE.equals(absent)) {
                // 并发下已被其它线程或 bump 写入，取缓存中的最新值，避免用旧值覆盖
                Integer fresh = parse(redisTemplate.opsForValue().get(key));
                if (fresh != null) {
                    return fresh;
                }
            }
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("token-version-write", e, null);
        }
        return version;
    }

    @Override
    public void bump(Long userId) {
        tokenVersionMapper.bump(userId);
        String key = RedisKeys.USER_TOKEN_VERSION + userId;
        try {
            Integer fresh = tokenVersionMapper.selectVersion(userId);
            if (fresh != null) {
                redisTemplate.opsForValue().set(key, String.valueOf(fresh), CACHE_TTL);
            } else {
                redisTemplate.delete(key);
            }
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("token-version-bump-cache", e, null);
            try {
                redisTemplate.delete(key);
            } catch (RuntimeException deleteError) {
                redisFailurePolicy.handle("token-version-cache-clear", deleteError, null);
            }
        }
    }

    private static Integer parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
