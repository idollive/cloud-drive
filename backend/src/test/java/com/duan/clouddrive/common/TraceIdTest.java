package com.duan.clouddrive.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 阶段 G2：traceId 贯穿响应头、统一返回体与日志 MDC。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TraceIdTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("未提供 X-Request-Id 时自动生成，响应头与响应体一致")
    void generatesTraceId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists(TraceIdFilter.TRACE_ID_HEADER))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();
        String header = result.getResponse().getHeader(TraceIdFilter.TRACE_ID_HEADER);
        String body = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("traceId").asText();
        assertThat(body).isEqualTo(header);
    }

    @Test
    @DisplayName("透传合法的 X-Request-Id")
    void echoesIncomingTraceId() throws Exception {
        String provided = "test-trace-abc-123";
        MvcResult result = mockMvc.perform(get("/api/v1/health")
                        .header(TraceIdFilter.TRACE_ID_HEADER, provided))
                .andExpect(status().isOk())
                .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, provided))
                .andReturn();
        String body = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("traceId").asText();
        assertThat(body).isEqualTo(provided);
    }

    @Test
    @DisplayName("非法 X-Request-Id 被丢弃并重新生成")
    void rejectsUnsafeIncomingTraceId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health")
                        .header(TraceIdFilter.TRACE_ID_HEADER, "bad trace id with spaces"))
                .andExpect(status().isOk())
                .andReturn();
        String header = result.getResponse().getHeader(TraceIdFilter.TRACE_ID_HEADER);
        assertThat(header).isNotBlank();
        assertThat(header).doesNotContain(" ");
    }
}