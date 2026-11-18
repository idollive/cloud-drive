package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 提取码校验结果：访问票据 + 有效期（秒）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class VerifyResultVO {

    private String accessToken;
    private Integer expiresIn;

    public static VerifyResultVO of(String accessToken, int expiresIn) {
        return new VerifyResultVO(accessToken, expiresIn);
    }
}
