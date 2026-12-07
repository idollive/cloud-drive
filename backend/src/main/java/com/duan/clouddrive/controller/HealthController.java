package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * 健康检查：用于验证服务是否启动成功。
 */
@Tag(name = "健康检查")
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    /** 从打包产物内的 pom.properties 读取版本，避免硬编码与 pom 脱节。 */
    private static final String APP_VERSION = resolveVersion();

    private static String resolveVersion() {
        try (InputStream in = HealthController.class
                .getResourceAsStream("/META-INF/maven/com.duan/cloud-drive/pom.properties")) {
            if (in != null) {
                Properties props = new Properties();
                props.load(in);
                String version = props.getProperty("version");
                if (version != null && !version.isBlank()) {
                    return version;
                }
            }
        } catch (IOException ignored) {
            // 读取失败按 unknown 处理，不影响健康检查主流程
        }
        return "unknown";
    }

    @Operation(summary = "服务健康状态")
    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("application", "cloud-drive");
        data.put("version", APP_VERSION);
        data.put("time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return Result.success(data);
    }
}
