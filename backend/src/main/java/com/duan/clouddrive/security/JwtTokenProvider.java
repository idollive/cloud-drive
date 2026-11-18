package com.duan.clouddrive.security;

import com.duan.clouddrive.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与解析（HS256，默认 2 小时）。
 */
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    /** 仓库内置的开发/演示默认密钥：生产 profile 下拒绝启动，避免默认密钥签发可伪造 Token。 */
    private static final String DEV_DEFAULT_SECRET = "cloud-drive-dev-secret-key-please-change-in-production-2026";
    private static final String COMPOSE_DEFAULT_SECRET = "cloud-drive-prod-secret-key-change-me-2026-32bytes";

    private final AppProperties appProperties;

    @Value("${spring.profiles.active:}")
    private String activeProfiles;

    private SecretKey secretKey;

    @PostConstruct
    void init() {
        String secret = appProperties.getJwt().getSecret();
        if (activeProfiles != null && activeProfiles.contains("prod")
                && (DEV_DEFAULT_SECRET.equals(secret) || COMPOSE_DEFAULT_SECRET.equals(secret))) {
            throw new IllegalStateException("生产环境禁止使用默认 JWT_SECRET，请按 deploy/.env.example 生成随机密钥");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET 长度不足：HS256 要求密钥至少 32 字节（当前 " + bytes.length + " 字节）");
        }
        this.secretKey = Keys.hmacShaKeyFor(bytes);
    }

    /**
     * 签发 Token，jti 用于登出黑名单；tv 为认证代次（改密/禁用后自增，使旧 Token 失效）。
     */
    public String generateToken(Long userId, String username, String nickname, String role, int tokenVersion) {
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(expiresInSeconds());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("nickname", nickname)
                .claim("role", role)
                .claim("tv", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expire))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并校验 Token，失败抛出 {@link JwtException}。
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long expiresInSeconds() {
        return appProperties.getJwt().getExpireMinutes() * 60;
    }
}
