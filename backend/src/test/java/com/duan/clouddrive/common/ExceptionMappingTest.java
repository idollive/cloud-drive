package com.duan.clouddrive.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B1-0 异常映射自测：各类异常不再落 200+50000。
 */
class ExceptionMappingTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("缺少请求参数：200 + 10001")
    void missingParameter() {
        ResponseEntity<Result<List<Map<String, String>>>> resp = handler.handleMissingParameter(
                new MissingServletRequestParameterException("page", "Long"));
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getBody().getCode()).isEqualTo(10001);
        assertThat(resp.getBody().getData()).extracting("field").containsExactly("page");
    }

    @Test
    @DisplayName("参数类型不匹配：200 + 10001")
    void typeMismatch() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "page", null, new IllegalArgumentException("bad"));
        ResponseEntity<Result<List<Map<String, String>>>> resp = handler.handleTypeMismatch(ex);
        assertThat(resp.getBody().getCode()).isEqualTo(10001);
    }

    @Test
    @DisplayName("请求体 JSON 非法：200 + 10001")
    void unreadableBody() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "bad json", new MockHttpInputMessage(new byte[0]));
        ResponseEntity<Result<List<Map<String, String>>>> resp = handler.handleNotReadable(ex);
        assertThat(resp.getBody().getCode()).isEqualTo(10001);
    }

    @Test
    @DisplayName("上传超限：200 + 30003")
    void maxUploadSize() {
        ResponseEntity<Result<Void>> resp = handler.handleMaxUploadSize(new MaxUploadSizeExceededException(1024));
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getBody().getCode()).isEqualTo(30003);
    }

    @Test
    @DisplayName("用户名唯一键冲突：200 + 10001（字段 username）")
    void duplicateUsername() {
        DuplicateKeyException ex = new DuplicateKeyException(
                "Duplicate entry 'test' for key 'sys_user.uk_sys_user_username'");
        ResponseEntity<Result<List<Map<String, String>>>> resp = handler.handleDuplicateKey(ex);
        assertThat(resp.getBody().getCode()).isEqualTo(10001);
        assertThat(resp.getBody().getData()).extracting("field").containsExactly("username");
    }

    @Test
    @DisplayName("方法级无权限：403 + 20003")
    void accessDenied() {
        ResponseEntity<Result<Void>> resp = handler.handleAccessDenied(new AccessDeniedException("denied"));
        assertThat(resp.getStatusCode().value()).isEqualTo(403);
        assertThat(resp.getBody().getCode()).isEqualTo(20003);
    }

    @Test
    @DisplayName("未登录业务异常：401 + 20002")
    void unauthorizedBusiness() {
        ResponseEntity<Result<Void>> resp = handler.handleBusiness(new BusinessException(ResultCode.UNAUTHORIZED));
        assertThat(resp.getStatusCode().value()).isEqualTo(401);
        assertThat(resp.getBody().getCode()).isEqualTo(20002);
    }

    @Test
    @DisplayName("MockHttpServletRequest 未使用（占位，保证编译期依赖）")
    void placeholder() {
        assertThat(new MockHttpServletRequest()).isNotNull();
    }
}
