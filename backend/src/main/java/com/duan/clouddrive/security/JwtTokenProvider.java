package com.duan.clouddrive.security;

import com.duan.clouddrive.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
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

    private final AppProperties appProperties;

    private SecretKey secretKey;

    @PostConstruct
    void init() {
        byte[] bytes = appProperties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET 长度不足：HS256 要求密钥至少 32 字节（当前 " + bytes.length + " 字节）");
        }
        this.secretKey = Keys.hmacShaKeyFor(bytes);
    }

    /**
     * 签发 Token，jti 用于登出黑名单。
     */
    public String generateToken(Long userId, String username, String nickname, String role) {
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(expiresInSeconds());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("nickname", nickname)
                .claim("role", role)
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
