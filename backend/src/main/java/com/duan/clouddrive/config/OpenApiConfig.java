package com.duan.clouddrive.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Knife4j 文档配置。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cloudDriveOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("个人云盘文件存储与分享系统 API")
                .version("v1")
                .description("接口统一前缀 /api/v1，返回体 {code, message, data}。")
                .contact(new Contact().name("vesperlight")));
    }
}
