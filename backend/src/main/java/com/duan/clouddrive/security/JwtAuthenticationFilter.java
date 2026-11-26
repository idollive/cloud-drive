package com.duan.clouddrive.security;

import com.duan.clouddrive.common.RedisKeys;
import com.duan.clouddrive.service.TokenVersionService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 解析 Authorization: Bearer &lt;token&gt;，校验通过后写入 SecurityContext。
 * 解析失败不抛异常，交给 AuthenticationEntryPoint 统一返回 401+20002。
 * 除签名/黑名单外还校验认证代次 tv：改密或禁用后旧 Token 立即失效（技术债 TD1）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final StringRedisTemplate redisTemplate;
    private final TokenVersionService tokenVersionService;
    private final RedisFailurePolicy redisFailurePolicy;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = tokenProvider.parse(token);
                Long userId = Long.valueOf(claims.getSubject());
                Integer tokenVersion = claims.get("tv", Integer.class);
                if (!isBlacklisted(claims.getId()) && isTokenVersionValid(userId, tokenVersion)) {
                    String role = claims.get("role", String.class);
                    LoginUser loginUser = new LoginUser(
                            userId,
                            claims.get("username", String.class),
                            claims.get("nickname", String.class),
                            role,
                            claims.getId(),
                            tokenVersion);
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            loginUser, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception e) {
                log.debug("JWT 校验失败: {}", e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isTokenVersionValid(Long userId, Integer tokenVersion) {
        int current = tokenVersionService.currentVersion(userId);
        if (current < 0) {
            // 用户不存在或已删除
            return false;
        }
        return tokenVersion == null ? current == 0 : tokenVersion == current;
    }

    private boolean isBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.TOKEN_BLACKLIST + jti));
        } catch (RuntimeException e) {
            return redisFailurePolicy.handle("jwt-blacklist-read", e, false);
        }
    }
}
