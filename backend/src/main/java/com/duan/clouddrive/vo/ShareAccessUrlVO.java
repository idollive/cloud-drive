package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 公开分享签名地址响应（Header 票据 + JSON 客户端）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareAccessUrlVO {

    private String url;
    private Integer expireSeconds;

    public static ShareAccessUrlVO of(String url, int expireSeconds) {
        return new ShareAccessUrlVO(url, expireSeconds);
    }
}
