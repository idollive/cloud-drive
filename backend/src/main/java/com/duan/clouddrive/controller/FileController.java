package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.BatchIdsRequest;
import com.duan.clouddrive.dto.BatchMoveRequest;
import com.duan.clouddrive.dto.CreateFileRequest;
import com.duan.clouddrive.dto.FileMoveRequest;
import com.duan.clouddrive.dto.MoveFolderRequest;
import com.duan.clouddrive.dto.RenameRequest;
import com.duan.clouddrive.dto.SaveContentRequest;
import com.duan.clouddrive.service.BundleService;
import com.duan.clouddrive.service.FileService;
import com.duan.clouddrive.service.FileVersionService;
import com.duan.clouddrive.service.UploadService;
import com.duan.clouddrive.vo.FilePreviewVO;
import com.duan.clouddrive.vo.FileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Tag(name = "文件")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;
    private final BundleService bundleService;
    private final FileVersionService fileVersionService;
    private final UploadService uploadService;
    private final AppProperties appProperties;

    @Operation(summary = "创建文本文件（md/txt/csv，内容直接写入并生成初始版本）")
    @PostMapping
    public Result<FileVO> create(@Valid @RequestBody CreateFileRequest request) {
        return Result.success(uploadService.createFile(request.getName(), request.getFolderId(), request.getContent()));
    }

    @Operation(summary = "文件列表")
    @GetMapping
    public Result<PageResult<FileVO>> list(@RequestParam(required = false) Long folderId,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int size,
                                           @RequestParam(defaultValue = "createTime") String sort,
                                           @RequestParam(defaultValue = "desc") String order) {
        return Result.success(fileService.list(folderId, keyword, page, Math.min(size, 100), sort, order));
    }

    @Operation(summary = "文件详情")
    @GetMapping("/{id}")
    public Result<FileVO> detail(@PathVariable Long id) {
        return Result.success(fileService.detail(id));
    }

    @Operation(summary = "重命名文件")
    @PutMapping("/{id}/rename")
    public Result<FileVO> rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request) {
        return Result.success(fileService.rename(id, request.getName()));
    }

    @Operation(summary = "复制文件到目标文件夹")
    @PostMapping("/{id}/copy")
    public Result<FileVO> copy(@PathVariable Long id, @RequestBody FileMoveRequest request) {
        return Result.success(fileService.copy(id, requireTarget(request)));
    }

    @Operation(summary = "移动文件")
    @PutMapping("/{id}/move")
    public Result<FileVO> move(@PathVariable Long id, @RequestBody FileMoveRequest request) {
        return Result.success(fileService.move(id, requireTarget(request)));
    }

    private Long requireTarget(FileMoveRequest request) {
        Long target = request == null ? null : request.resolveTarget();
        if (target == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return target;
    }

    @Operation(summary = "下载文件（302 到 5 分钟签名 URL）")
    @GetMapping("/{id}/download")
    public ResponseEntity<Void> download(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(fileService.downloadUrl(id)))
                .build();
    }

    @Operation(summary = "下载签名 URL（前端直接下载用）")
    @GetMapping("/{id}/download/url")
    public Result<Map<String, Object>> downloadUrl(@PathVariable Long id) {
        return Result.success(Map.of("url", fileService.downloadUrl(id),
                "expireSeconds", appProperties.getStorage().getPresignSeconds()));
    }

    @Operation(summary = "删除文件（入回收站）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return Result.success();
    }

    @Operation(summary = "在线预览 URL（inline 签名）")
    @GetMapping("/{id}/preview/url")
    public Result<FilePreviewVO> previewUrl(@PathVariable Long id) {
        return Result.success(fileService.previewUrl(id));
    }

    @Operation(summary = "预览内容（同源流式，供 Markdown/Word 渲染）")
    @GetMapping("/{id}/preview/content")
    public void previewContent(@PathVariable Long id, HttpServletResponse response) throws IOException {
        fileService.writePreviewContent(id, response);
    }

    @Operation(summary = "保存在线编辑内容（Markdown，生成新版本）")
    @PutMapping("/{id}/content")
    public Result<FileVO> saveContent(@PathVariable Long id, @Valid @RequestBody SaveContentRequest request) {
        return Result.success(fileVersionService.saveContent(id,
                request.getContent().getBytes(StandardCharsets.UTF_8), request.getBaseVersion(), request.getRemark()));
    }

    @Operation(summary = "批量删除文件（入回收站）")
    @PostMapping("/batch/delete")
    public Result<Integer> batchDelete(@Valid @RequestBody BatchIdsRequest request) {
        return Result.success(fileService.batchDelete(request.getFileIds()));
    }

    @Operation(summary = "批量移动文件")
    @PutMapping("/batch/move")
    public Result<Integer> batchMove(@Valid @RequestBody BatchMoveRequest request) {
        return Result.success(fileService.batchMove(request.getFileIds(), request.getFolderId()));
    }

    @Operation(summary = "批量下载文件（ZIP 流式）")
    @PostMapping("/batch/download")
    public void batchDownload(@Valid @RequestBody BatchIdsRequest request, HttpServletResponse response) throws IOException {
        String name = "files-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".zip";
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8).build().toString());
        bundleService.writeFilesZip(request.getFileIds(), response.getOutputStream());
    }
}