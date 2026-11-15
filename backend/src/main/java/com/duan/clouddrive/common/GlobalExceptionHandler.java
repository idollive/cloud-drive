package com.duan.clouddrive.common;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 全局异常处理：所有异常转换为统一返回体。
 *
 * <p>约定（CONVENTIONS.md §3.3 / docs/03 §10)：除 401/403、404/405 外，HTTP 状态码统一为 200，
 * 业务结果由 body 中的 code 表达。Security 过滤器链上的异常由 EntryPoint / AccessDeniedHandler 处理。</p>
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

    /** @Validated 在方法参数上触发的约束校验。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleHandlerMethodValidation(HandlerMethodValidationException e) {
        log.debug("方法参数校验失败: {}", e.getMessage());
        return ResponseEntity.ok(paramResult(List.of(fieldError("params", "请求参数不合法"))));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleConstraintViolation(ConstraintViolationException e) {
        List<Map<String, String>> errors = new ArrayList<>();
        if (e.getConstraintViolations() != null) {
            e.getConstraintViolations().forEach(v -> errors.add(fieldError(
                    v.getPropertyPath() == null ? "params" : v.getPropertyPath().toString(),
                    v.getMessage())));
        }
        if (errors.isEmpty()) {
            errors.add(fieldError("params", "请求参数不合法"));
        }
        return ResponseEntity.ok(paramResult(errors));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleMissingParameter(MissingServletRequestParameterException e) {
        return ResponseEntity.ok(paramResult(List.of(
                fieldError(e.getParameterName(), "缺少必填参数 " + e.getParameterName()))));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.ok(paramResult(List.of(
                fieldError(e.getName(), "参数 " + e.getName() + " 类型不正确"))));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleNotReadable(HttpMessageNotReadableException e) {
        log.debug("请求体解析失败: {}", e.getMessage());
        return ResponseEntity.ok(paramResult(List.of(fieldError("body", "请求体格式不正确"))));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleMediaType(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.ok(paramResult(List.of(fieldError("Content-Type", "请求体格式不支持"))));
    }

    /** 唯一键冲突：用户名冲突返回 20005，其余按参数冲突返回 10001，避免落 50000。 */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<List<Map<String, String>>>> handleDuplicateKey(DuplicateKeyException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        log.warn("唯一键冲突: {}", message);
        if (message.contains("uk_sys_user_username")) {
            return ResponseEntity.ok(paramResult(List.of(
                    fieldError("username", ResultCode.USERNAME_EXISTS.getMessage()))));
        }
        return ResponseEntity.ok(paramResult(List.of(fieldError("data", "已存在相同记录，请勿重复提交"))));
    }

    /** 文件超出 multipart 限制。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("上传超出限制: {}", e.getMessage());
        return ResponseEntity.ok(Result.fail(ResultCode.FILE_TOO_LARGE));
    }

    /** 方法级鉴权失败（@PreAuthorize）。 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException e) {
        log.debug("无权限访问: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Result.fail(ResultCode.FORBIDDEN));
    }

    /** 控制器内认证异常兜底。 */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Result<Void>> handleAuthentication(AuthenticationException e) {
        log.debug("认证失败: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Result.fail(ResultCode.UNAUTHORIZED));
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
        return paramResult(errors);
    }

    private Result<List<Map<String, String>>> paramResult(List<Map<String, String>> errors) {
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), ResultCode.PARAM_ERROR.getMessage(), errors);
    }

    private Map<String, String> toFieldError(FieldError error) {
        return fieldError(error.getField(), error.getDefaultMessage());
    }

    private Map<String, String> fieldError(String field, String message) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("field", field);
        item.put("message", message == null ? "参数不合法" : message);
        return item;
    }
}
