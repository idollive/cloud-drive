package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.SysUser;
import lombok.Data;

@Data
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String email;
    private String phone;
    private String avatar;
    private String role;
    private Long quotaBytes;
    private Long usedBytes;

    public static UserVO from(SysUser user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setAvatar(user.getAvatar());
        vo.setRole(user.getRole());
        vo.setQuotaBytes(user.getQuotaBytes());
        vo.setUsedBytes(user.getUsedBytes());
        return vo;
    }
}
