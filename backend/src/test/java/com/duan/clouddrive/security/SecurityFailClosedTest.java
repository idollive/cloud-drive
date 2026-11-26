package com.duan.clouddrive.security;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.LoginRequest;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.service.TokenVersionService;
import com.duan.clouddrive.service.impl.AuthServiceImpl;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityFailClosedTest {

    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private TokenVersionService tokenVersionService;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private OperationLogService operationLogService;
    @Mock
    private SysConfigService sysConfigService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("fail-closed：Redis 黑名单不可确认时不认证已签名 Token")
    void failClosedRejectsUnavailableBlacklistCheck() throws Exception {
        AppProperties properties = properties(true);
        RedisFailurePolicy policy = new RedisFailurePolicy(properties);
        when(redisTemplate.hasKey(anyString())).thenThrow(new IllegalStateException("redis down"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                tokenProvider, redisTemplate, tokenVersionService, policy);

        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request(), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        assertThat(policy.failureCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("fail-open：保留开发环境原有降级行为，已签名 Token 可继续认证")
    void failOpenKeepsExistingBlacklistFallback() throws Exception {
        AppProperties properties = properties(false);
        RedisFailurePolicy policy = new RedisFailurePolicy(properties);
        when(redisTemplate.hasKey(anyString())).thenThrow(new IllegalStateException("redis down"));
        when(tokenVersionService.currentVersion(7L)).thenReturn(0);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                tokenProvider, redisTemplate, tokenVersionService, policy);

        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        LoginUser principal = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(principal.getId()).isEqualTo(7L);
        assertThat(policy.failureCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("fail-closed：登录失败计数不可用时在密码校验前拒绝")
    void failClosedRejectsLoginBeforePasswordCheck() {
        AppProperties properties = properties(true);
        RedisFailurePolicy policy = new RedisFailurePolicy(properties);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenThrow(new IllegalStateException("redis down"));
        AuthServiceImpl authService = new AuthServiceImpl(sysUserMapper, passwordEncoder, tokenProvider,
                redisTemplate, properties, operationLogService, sysConfigService, policy);
        LoginRequest request = new LoginRequest();
        request.setUsername("test");
        request.setPassword("test123456");

        assertThatThrownBy(() -> authService.login(request, "127.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.SYSTEM_ERROR));
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    @DisplayName("统一策略：fail-open 返回调用方回退值并累计故障次数")
    void failOpenReturnsFallbackAndCountsFailures() {
        RedisFailurePolicy policy = new RedisFailurePolicy(properties(false));

        String fallback = policy.handle("test-operation", new IllegalStateException("redis down"), "fallback");
        String second = policy.handle("test-operation", new IllegalStateException("redis down"), "second");

        assertThat(fallback).isEqualTo("fallback");
        assertThat(second).isEqualTo("second");
        assertThat(policy.failureCount()).isEqualTo(2);
    }

    private AppProperties properties(boolean failClosed) {
        AppProperties properties = new AppProperties();
        properties.getSecurity().setRedisFailClosed(failClosed);
        return properties;
    }

    private MockHttpServletRequest request() {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("7");
        when(claims.getId()).thenReturn("jti-1");
        when(claims.get("tv", Integer.class)).thenReturn(0);
        lenient().when(claims.get("role", String.class)).thenReturn("USER");
        lenient().when(claims.get("username", String.class)).thenReturn("tester");
        lenient().when(claims.get("nickname", String.class)).thenReturn("测试用户");
        when(tokenProvider.parse("valid-token")).thenReturn(claims);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/files");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer valid-token");
        return request;
    }
}
