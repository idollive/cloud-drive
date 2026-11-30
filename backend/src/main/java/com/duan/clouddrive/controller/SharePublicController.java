package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.VerifyExtractCodeRequest;
import com.duan.clouddrive.service.ShareService;
import com.duan.clouddrive.vo.ShareAccessUrlVO;
import com.duan.clouddrive.vo.ShareItemVO;
import com.duan.clouddrive.vo.SharePublicVO;
import com.duan.clouddrive.vo.VerifyResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ContentDisposition;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 公开分享访问接口（无需登录，SecurityConfig 已放行 /api/v1/s/**）。 */
@Slf4j
@Tag(name = "公开分享")
@RestController
@RequestMapping("/api/v1/s")
@RequiredArgsConstructor
public class SharePublicController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final ShareService shareService;
    private final AppProperties appProperties;

    @Operation(summary = "分享元数据（验票前仅返回最小信息）")
    @GetMapping("/{code}")
    public Result<SharePublicVO> meta(@PathVariable String code,
                                      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                      @RequestParam(required = false) String accessToken) {
        return Result.success(shareService.publicMeta(code, resolveTicket(authorization, accessToken)));
    }

    @Operation(summary = "校验提取码，返回访问票据")
    @PostMapping("/{code}/verify")
    public Result<VerifyResultVO> verify(@PathVariable String code,
                                         @RequestBody(required = false) VerifyExtractCodeRequest request) {
        return Result.success(shareService.verify(code, request == null ? null : request.getExtractCode()));
    }

    @Operation(summary = "文件夹分享的条目列表")
    @GetMapping("/{code}/items")
    public Result<List<ShareItemVO>> items(@PathVariable String code,
                                           @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                           @RequestParam(required = false) String accessToken) {
        return Result.success(shareService.items(code, resolveTicket(authorization, accessToken)));
    }

    @Operation(summary = "在线预览（Header + JSON 返回签名 URL；旧 query 兼容 302）")
    @GetMapping("/{code}/preview")
    public ResponseEntity<?> preview(@PathVariable String code,
                                     @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                     @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept,
                                     @RequestParam(required = false) String accessToken,
                                     @RequestParam(required = false) Long fileId) {
        String url = shareService.previewUrl(code, resolveTicket(authorization, accessToken), fileId);
        return accessResponse(url, accept);
    }

    @Operation(summary = "下载（Header + JSON 返回签名 URL；旧 query 兼容 302）")
    @GetMapping("/{code}/download")
    public ResponseEntity<?> download(@PathVariable String code,
                                      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                      @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept,
                                      @RequestParam(required = false) String accessToken,
                                      @RequestParam(required = false) Long fileId) {
        String url = shareService.downloadUrl(code, resolveTicket(authorization, accessToken), fileId);
        return accessResponse(url, accept);
    }

    @Operation(summary = "文件夹分享打包下载（ZIP）")
    @GetMapping("/{code}/download/zip")
    public void downloadZip(@PathVariable String code,
                            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                            @RequestParam(required = false) String accessToken,
                            HttpServletResponse response) throws IOException {
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("share-" + code + ".zip", StandardCharsets.UTF_8).build().toString());
        shareService.folderZip(code, resolveTicket(authorization, accessToken), response.getOutputStream());
    }

    @Operation(summary = "游客上传（仅 UPLOAD 权限）")
    @PostMapping("/{code}/upload")
    public Result<ShareItemVO> upload(@PathVariable String code,
                                      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                      @RequestParam(required = false) String accessToken,
                                      @RequestParam MultipartFile file) {
        return Result.success(shareService.guestUpload(code, resolveTicket(authorization, accessToken), file));
    }

    private ResponseEntity<?> accessResponse(String url, String accept) {
        if (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)) {
            int expireSeconds = Math.max(appProperties.getStorage().getPresignSeconds(), 1);
            return ResponseEntity.ok(Result.success(ShareAccessUrlVO.of(url, expireSeconds)));
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }

    /** Header 优先；query 仅保留一个版本兼容，日志不记录票据内容。 */
    private String resolveTicket(String authorization, String queryToken) {
        if (StringUtils.hasText(authorization) && authorization.startsWith(BEARER_PREFIX)) {
            return authorization.substring(BEARER_PREFIX.length()).trim();
        }
        if (StringUtils.hasText(queryToken)) {
            log.warn("收到 query accessToken 的旧版分享请求，请迁移到 Authorization Header");
        }
        return queryToken;
    }
}
