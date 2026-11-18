package com.duan.clouddrive.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 请求相关工具：客户端 IP、当前请求。
 * 默认只信任 TCP 对端地址；仅当显式开启 app.security.trust-forwarded-headers=true（部署在可信反向代理之后）时
 * 才采信 X-Forwarded-For / X-Real-IP，避免客户端伪造 IP 绕过登录/限流（技术债 TD2）。
 */
public final class RequestUtils {

    private static volatile boolean trustForwardedHeaders = false;

    private RequestUtils() {
    }

    /** 由 ClientIpConfig 在启动时按配置注入。 */
    public static void setTrustForwardedHeaders(boolean trust) {
        trustForwardedHeaders = trust;
    }

    public static String clientIp(HttpServletRequest request) {
        if (trustForwardedHeaders) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (StringUtils.hasText(forwarded)) {
                // 取最右一跳：由可信反向代理追加，左侧条目可被客户端伪造
                String[] hops = forwarded.split(",");
                for (int i = hops.length - 1; i >= 0; i--) {
                    if (StringUtils.hasText(hops[i])) {
                        return hops[i].trim();
                    }
                }
            }
            String realIp = request.getHeader("X-Real-IP");
            if (StringUtils.hasText(realIp)) {
                return realIp.trim();
            }
        }
        return request.getRemoteAddr();
    }

    public static HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    public static String currentClientIp() {
        HttpServletRequest request = currentRequest();
        return request == null ? "unknown" : clientIp(request);
    }

    public static String currentUserAgent() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : request.getHeader("User-Agent");
    }
}
