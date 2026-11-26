package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.RedisKeys;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.LoginRequest;
import com.duan.clouddrive.dto.RegisterRequest;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.JwtTokenProvider;
import com.duan.clouddrive.security.RedisFailurePolicy;
import com.duan.clouddrive.service.AuthService;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.SysConfigService;
import com.duan.clouddrive.vo.LoginVO;
import com.duan.clouddrive.vo.UserVO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final int MAX_LOGIN_FAIL = 5;
    private static final Duration LOGIN_FAIL_TTL = Duration.ofMinutes(10);

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final StringRedisTemplate redisTemplate;
    private final AppProperties appProperties;
    private final OperationLogService operationLogService;
    private final SysConfigService sysConfigService;
    private final RedisFailurePolicy redisFailurePolicy;

    @Override
    public UserVO register(RegisterRequest request) {
        // 阶段 C 审查修复：管理端 sys_config.register_enabled 真正生效
        if (!sysConfigService.registerEnabled()) {
            throw new BusinessException(ResultCode.REGISTER_DISABLED);
        }
        Long exists = sysUserMapper.selectCount(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, request.getUsername()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS);
        }
        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(StringUtils.hasText(request.getNickname()) ? request.getNickname() : request.getUsername());
        user.setRole("USER");
        user.setStatus(1);
        user.setQuotaBytes(sysConfigService.defaultQuotaBytes());
        user.setUsedBytes(0L);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        sysUserMapper.insert(user);
        operationLogService.record(user.getId(), "auth", "register", "user", user.getId(), "注册账号");
        return UserVO.from(user);
    }

    @Override
    public LoginVO login(LoginRequest request, String ip) {
        String failKey = RedisKeys.LOGIN_FAIL + request.getUsername() + ":" + ip;
        int fails = currentFailCount(failKey);
        if (fails >= MAX_LOGIN_FAIL) {
            throw new BusinessException(ResultCode.LOGIN_LOCKED);
        }
        SysUser user = sysUserMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, request.getUsername()));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            long count = incrementFail(failKey);
            if (count >= MAX_LOGIN_FAIL) {
                throw new BusinessException(ResultCode.LOGIN_LOCKED);
            }
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BusinessException(ResultCode.USER_DISABLED);
        }
        try {
            redisTemplate.delete(failKey);
        } catch (RuntimeException e) {
            redisFailurePolicy.handle("login-fail-clear", e, null);
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLastLoginTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        user.setLastLoginTime(update.getLastLoginTime());
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String token = tokenProvider.generateToken(user.getId(), user.getUsername(), user.getNickname(), user.getRole(), tokenVersion);
        operationLogService.record(user.getId(), "auth", "login", "user", user.getId(), "登录成功");
        return new LoginVO(token, tokenProvider.expiresInSeconds(), UserVO.from(user));
    }

    @Override
    public void logout(String token) {
        if (!StringUtils.hasText(token)) {
            return;
        }
        try {
            Claims claims = tokenProvider.parse(token);
            String jti = claims.getId();
            long remaining = (claims.getExpiration().getTime() - System.currentTimeMillis()) / 1000;
            if (jti != null && remaining > 0) {
                try {
                    redisTemplate.opsForValue().set(RedisKeys.TOKEN_BLACKLIST + jti, "1", Duration.ofSeconds(remaining));
                } catch (RuntimeException e) {
                    redisFailurePolicy.handle("jwt-blacklist-write", e, null);
                }
            }
            Long userId = null;
            try {
                userId = Long.valueOf(claims.getSubject());
            } catch (NumberFormatException ignored) {
                // 忽略
            }
            operationLogService.record(userId, "auth", "logout", "user", userId, "退出登录");
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("退出登录时 Token 已失效: {}", e.getMessage());
        }
    }

    private int currentFailCount(String failKey) {
        String value;
        try {
            value = redisTemplate.opsForValue().get(failKey);
        } catch (RuntimeException e) {
            return redisFailurePolicy.handle("login-fail-read", e, 0);
        }
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private long incrementFail(String failKey) {
        try {
            Long count = redisTemplate.opsForValue().increment(failKey);
            if (count != null && count == 1L) {
                redisTemplate.expire(failKey, LOGIN_FAIL_TTL);
            }
            return count == null ? 0L : count;
        } catch (RuntimeException e) {
            return redisFailurePolicy.handle("login-fail-increment", e, 0L);
        }
    }
}
