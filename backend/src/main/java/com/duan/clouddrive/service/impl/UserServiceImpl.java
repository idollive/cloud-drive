package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.dto.ChangePasswordRequest;
import com.duan.clouddrive.dto.UpdateProfileRequest;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.TokenVersionService;
import com.duan.clouddrive.service.UserService;
import com.duan.clouddrive.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final OperationLogService operationLogService;
    private final TokenVersionService tokenVersionService;

    @Override
    public UserVO getMe() {
        return UserVO.from(requireCurrentUser());
    }

    @Override
    public UserVO updateProfile(UpdateProfileRequest request) {
        SysUser user = requireCurrentUser();
        if (request.getNickname() != null) {
            user.setNickname(request.getNickname());
        }
        if (request.getEmail() != null) {
            user.setEmail(request.getEmail());
        }
        if (StringUtils.hasText(request.getAvatar())) {
            user.setAvatar(request.getAvatar());
        }
        user.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(user);
        operationLogService.record(user.getId(), "user", "update-profile", "user", user.getId(), "修改个人资料");
        return UserVO.from(user);
    }

    @Override
    public void changePassword(ChangePasswordRequest request) {
        SysUser user = requireCurrentUser();
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.OLD_PASSWORD_ERROR);
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(request.getNewPassword()));
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        // TD1：改密后旧 Token 立即失效
        tokenVersionService.bump(user.getId());
        operationLogService.record(user.getId(), "user", "change-password", "user", user.getId(), "修改密码");
    }

    private SysUser requireCurrentUser() {
        SysUser user = sysUserMapper.selectById(SecurityUtils.currentUserId());
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }
}
