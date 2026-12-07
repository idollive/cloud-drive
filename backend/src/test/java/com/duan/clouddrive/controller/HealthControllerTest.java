package com.duan.clouddrive.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import com.duan.clouddrive.security.JwtTokenProvider;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A4 骨架自测：健康检查正常分支 + 404/405 两个异常分支。
 * 受保护路径先经过 Security 过滤器链，未登录访问未知 /api/v1 路径返回 401（见 SecurityErrorChannelTest）；
 * 这里携带合法 Token 验证路由层的 404。
 * MockMvc 不对外发起连接，不依赖 MySQL / Redis / SeaweedFS。
 */
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Test
    @DisplayName("GET /api/v1/health 返回 200 与统一返回体")
    void healthReturnsOk() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.application").value("cloud-drive"))
                .andExpect(jsonPath("$.data.version").isNotEmpty());
    }

    @Test
    @DisplayName("未知路径返回 404 与 code=10002")
    void unknownPathReturns404() throws Exception {
        String token = tokenProvider.generateToken(1L, "test", "测试用户", "USER", 0);
        mockMvc.perform(get("/api/v1/does-not-exist").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(10002));
    }

    @Test
    @DisplayName("错误请求方法返回 405 与 code=10003")
    void wrongMethodReturns405() throws Exception {
        mockMvc.perform(post("/api/v1/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value(10003));
    }
}