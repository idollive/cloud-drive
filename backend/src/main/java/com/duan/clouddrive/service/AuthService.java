package com.duan.clouddrive.service;

import com.duan.clouddrive.dto.LoginRequest;
import com.duan.clouddrive.dto.RegisterRequest;
import com.duan.clouddrive.vo.LoginVO;
import com.duan.clouddrive.vo.UserVO;

public interface AuthService {

    /** 注册，返回新用户信息。 */
    UserVO register(RegisterRequest request);

    /** 登录，返回 Token。 */
    LoginVO login(LoginRequest request, String ip);

    /** 退出登录，Token 加入黑名单。 */
    void logout(String token);
}
