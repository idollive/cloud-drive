package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.MergeUploadRequest;
import com.duan.clouddrive.dto.UploadCheckRequest;
import com.duan.clouddrive.dto.UploadInitRequest;
import com.duan.clouddrive.service.UploadService;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.UploadCheckVO;
import com.duan.clouddrive.vo.UploadInitVO;
import com.duan.clouddrive.vo.UploadStatusVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "上传与下载")
@RestController
@RequestMapping("/api/v1/files/upload")
@RequiredArgsConstructor
public class UploadController {

    private final UploadService uploadService;

    @Operation(summary = "秒传校验")
    @PostMapping("/check")
    public Result<UploadCheckVO> check(@Valid @RequestBody UploadCheckRequest request) {
        return Result.success(uploadService.check(request));
    }

    @Operation(summary = "初始化上传")
    @PostMapping("/init")
    public Result<UploadInitVO> init(@Valid @RequestBody UploadInitRequest request) {
        return Result.success(uploadService.init(request));
    }

    @Operation(summary = "查询上传会话（断点续传）")
    @GetMapping("/{uploadId}")
    public Result<UploadStatusVO> status(@PathVariable String uploadId) {
        return Result.success(uploadService.status(uploadId));
    }

    @Operation(summary = "上传分片")
    @PostMapping(value = "/chunk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<UploadStatusVO> chunk(@RequestParam String uploadId,
                                        @RequestParam @Min(0) int chunkIndex,
                                        @RequestParam MultipartFile chunk,
                                        @RequestParam(required = false) String chunkSha256) {
        return Result.success(uploadService.uploadChunk(uploadId, chunkIndex, chunk, chunkSha256));
    }

    @Operation(summary = "合并分片（传 fileId 时覆盖上传到已有文件）")
    @PostMapping("/merge")
    public Result<FileVO> merge(@Valid @RequestBody MergeUploadRequest request) {
        return Result.success(uploadService.merge(request.getUploadId(), request.getFileId()));
    }
}
