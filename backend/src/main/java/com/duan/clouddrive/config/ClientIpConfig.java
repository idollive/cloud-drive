package com.duan.clouddrive.config;

import com.duan.clouddrive.util.RequestUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 按 app.security.trust-forwarded-headers 决定是否采信代理传入的客户端 IP（TD2）。
 */
@Component
@RequiredArgsConstructor
public class ClientIpConfig {

    private final AppProperties appProperties;

    @PostConstruct
    void init() {
        RequestUtils.setTrustForwardedHeaders(appProperties.getSecurity().isTrustForwardedHeaders());
    }
}
