package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.SysUser;
import lombok.Data;

import java.time.LocalDateTime;

/** 管理端用户列表项。 */
@Data
public class AdminUserVO {

    private Long id;
    private String username;
    private String nickname;
    private String email;
    /** USER / ADMIN */
    private String role;
    /** 1 正常 0 禁用 */
    private Integer status;
    private Long quotaBytes;
    private Long usedBytes;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;

    public static AdminUserVO from(SysUser user) {
        AdminUserVO vo = new AdminUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setQuotaBytes(user.getQuotaBytes());
        vo.setUsedBytes(user.getUsedBytes());
        vo.setLastLoginTime(user.getLastLoginTime());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
