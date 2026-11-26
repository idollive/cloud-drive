package com.duan.clouddrive.security;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis 安全依赖的统一故障策略。
 *
 * <p>开发环境可降级保持原有行为；生产环境开启 fail-closed 后，无法确认黑名单、
 * 登录计数或分享票据状态时直接拒绝，不把“缓存不可用”当成“校验通过”。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisFailurePolicy {

    private final AppProperties appProperties;
    private final AtomicLong failureCount = new AtomicLong();

    /**
     * 处理一次 Redis 故障。
     *
     * @param operation 操作名称（不携带 Token、用户名等敏感值）
     * @param error     原始异常
     * @param fallback  fail-open 时的回退值
     */
    public <T> T handle(String operation, RuntimeException error, T fallback) {
        long count = failureCount.incrementAndGet();
        boolean failClosed = appProperties.getSecurity().isRedisFailClosed();
        log.warn("Redis 安全依赖异常: operation={}, failureCount={}, failClosed={}, cause={}",
                operation, count, failClosed, error.getMessage());
        if (failClosed) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "安全校验暂时不可用，请稍后重试");
        }
        return fallback;
    }

    public long failureCount() {
        return failureCount.get();
    }
}
