package com.duan.clouddrive.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 全局异常处理：所有异常转换为统一返回体。
 *
 * <p>约定（CONVENTIONS.md §3.3 / docs/03 §10）：除 401/403、404/405 外，HTTP 状态码统一为 200，
 * 业务结果由 body 中的 code 表达。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e) {
        ResultCode rc = e.getResultCode();
        HttpStatus status = HttpStatus.OK;
        if (rc == ResultCode.UNAUTHORIZED) {
            status = HttpStatus.UNAUTHORIZED;
        } else if (rc == ResultCode.FORBIDDEN) {
            status = HttpStatus.FORBIDDEN;
        }
        return ResponseEntity.status(status).body(Result.fail(rc.getCode(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleValid(MethodArgumentNotValidException e) {
        return ResponseEntity.ok(paramError(e.getBindingResult()));
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleBind(BindException e) {
        return ResponseEntity.ok(paramError(e.getBindingResult()));
    }

    /** Spring 6.1 起，静态资源/未知路径默认抛出该异常。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResource(NoResourceFoundException e) {
        log.debug("资源不存在: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.fail(ResultCode.RESOURCE_NOT_FOUND.getCode(),
                        ResultCode.RESOURCE_NOT_FOUND.getMessage()));
    }

    /** 仅在 spring.mvc.throw-exception-if-no-handler-found=true 时触发，保留兼容。 */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> handleNoHandler(NoHandlerFoundException e) {
        log.debug("Handler 不存在: {} {}", e.getHttpMethod(), e.getRequestURL());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.fail(ResultCode.RESOURCE_NOT_FOUND.getCode(),
                        ResultCode.RESOURCE_NOT_FOUND.getMessage()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.debug("请求方法不支持: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(Result.fail(ResultCode.METHOD_NOT_ALLOWED.getCode(),
                        ResultCode.METHOD_NOT_ALLOWED.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("未处理的系统异常", e);
        return ResponseEntity.ok(Result.fail(ResultCode.SYSTEM_ERROR));
    }

    private Result<List<Map<String, String>>> paramError(BindingResult bindingResult) {
        List<Map<String, String>> errors = bindingResult.getFieldErrors().stream()
                .map(this::toFieldError)
                .collect(Collectors.toList());
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), ResultCode.PARAM_ERROR.getMessage(), errors);
    }

    private Map<String, String> toFieldError(FieldError error) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("field", error.getField());
        item.put("message", error.getDefaultMessage());
        return item;
    }
}
