package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.security.JwtTokenProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B1-0 认证错误通道自测：过滤器链 401 与 403 均输出统一返回体。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SecurityErrorChannelTest.TestEndpoints.class)
class SecurityErrorChannelTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Test
    @DisplayName("未携带 Token 访问受保护接口：401 + 20002")
    void noTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20002));
    }

    @Test
    @DisplayName("Token 非法：401 + 20002")
    void invalidTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20002));
    }

    @Test
    @DisplayName("普通用户访问管理员接口：403 + 20003")
    void forbiddenReturns403() throws Exception {
        String token = tokenProvider.generateToken(1L, "test", "测试用户", "USER", 0);
        mockMvc.perform(get("/api/v1/test/admin").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));
    }

    @TestConfiguration
    static class TestEndpoints {
        @Bean
        AdminOnlyEndpoint adminOnlyEndpoint() {
            return new AdminOnlyEndpoint();
        }
    }

    @RestController
    static class AdminOnlyEndpoint {
        @GetMapping("/api/v1/test/admin")
        @PreAuthorize("hasRole('ADMIN')")
        public Result<String> admin() {
            return Result.success("ok");
        }
    }
}
