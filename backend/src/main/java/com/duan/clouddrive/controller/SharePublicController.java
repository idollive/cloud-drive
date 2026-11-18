package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.VerifyExtractCodeRequest;
import com.duan.clouddrive.service.ShareService;
import com.duan.clouddrive.vo.ShareItemVO;
import com.duan.clouddrive.vo.SharePublicVO;
import com.duan.clouddrive.vo.VerifyResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;

/**
 * 公开分享访问接口（无需登录，SecurityConfig 已放行 /api/v1/s/**）。
 *
 * <p>有提取码的分享需先调用 verify 获取 accessToken，再在 items/preview/download/upload 中携带。</p>
 */
@Tag(name = "公开分享")
@RestController
@RequestMapping("/api/v1/s")
@RequiredArgsConstructor
public class SharePublicController {

    private final ShareService shareService;

    @Operation(summary = "分享元数据（是否需要提取码）")
    @GetMapping("/{code}")
    public Result<SharePublicVO> meta(@PathVariable String code) {
        return Result.success(shareService.publicMeta(code));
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
                                           @RequestParam(required = false) String accessToken) {
        return Result.success(shareService.items(code, accessToken));
    }

    @Operation(summary = "在线预览（302 到 5 分钟签名 URL）")
    @GetMapping("/{code}/preview")
    public ResponseEntity<Void> preview(@PathVariable String code,
                                        @RequestParam(required = false) String accessToken,
                                        @RequestParam(required = false) Long fileId) {
        return redirect(shareService.previewUrl(code, accessToken, fileId));
    }

    @Operation(summary = "下载（302 到 5 分钟签名 URL）")
    @GetMapping("/{code}/download")
    public ResponseEntity<Void> download(@PathVariable String code,
                                         @RequestParam(required = false) String accessToken,
                                         @RequestParam(required = false) Long fileId) {
        return redirect(shareService.downloadUrl(code, accessToken, fileId));
    }

    @Operation(summary = "游客上传（仅 UPLOAD 权限）")
    @PostMapping("/{code}/upload")
    public Result<ShareItemVO> upload(@PathVariable String code,
                                      @RequestParam(required = false) String accessToken,
                                      @RequestParam MultipartFile file) {
        return Result.success(shareService.guestUpload(code, accessToken, file));
    }

    private ResponseEntity<Void> redirect(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }
}
