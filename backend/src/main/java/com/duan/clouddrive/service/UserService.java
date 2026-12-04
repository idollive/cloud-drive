package com.duan.clouddrive.service;

import com.duan.clouddrive.dto.ChangePasswordRequest;
import com.duan.clouddrive.dto.UpdateProfileRequest;
import com.duan.clouddrive.vo.UserOverviewVO;
import com.duan.clouddrive.vo.UserVO;

public interface UserService {

    /** 当前登录用户信息。 */
    UserVO getMe();

    /** 修改昵称/邮箱/头像。 */
    UserVO updateProfile(UpdateProfileRequest request);

    /** 修改密码。 */
    void changePassword(ChangePasswordRequest request);

    /** 我的空间概览（docs/15 用户端数据可用子集）。 */
    UserOverviewVO overview();
}
