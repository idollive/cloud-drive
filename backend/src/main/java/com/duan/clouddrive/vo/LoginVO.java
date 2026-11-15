package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginVO {

    private String token;
    private long expiresIn;
    private UserVO user;
}
