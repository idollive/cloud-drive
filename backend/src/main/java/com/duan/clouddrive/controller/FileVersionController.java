package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.service.FileVersionService;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.FileVersionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * 文件历史版本接口（C4）：列表、回滚、下载、删除。
 */
@Tag(name = "文件版本")
@RestController
@RequestMapping("/api/v1/files/{id}/versions")
@RequiredArgsConstructor
public class FileVersionController {

    private final FileVersionService fileVersionService;

    @Operation(summary = "历史版本列表（按版本号倒序）")
    @GetMapping
    public Result<List<FileVersionVO>> list(@PathVariable("id") Long id) {
        return Result.success(fileVersionService.list(id));
    }

    @Operation(summary = "回滚到指定版本（生成新版本）")
    @PostMapping("/{versionNo}/rollback")
    public Result<FileVO> rollback(@PathVariable("id") Long id,
                                   @PathVariable("versionNo") Integer versionNo) {
        return Result.success(fileVersionService.rollback(id, versionNo));
    }

    @Operation(summary = "下载指定版本（302 到 5 分钟签名 URL）")
    @GetMapping("/{versionNo}/download")
    public ResponseEntity<Void> download(@PathVariable("id") Long id,
                                         @PathVariable("versionNo") Integer versionNo) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(fileVersionService.downloadUrl(id, versionNo)))
                .build();
    }

    @Operation(summary = "删除历史版本（当前版本不可删除）")
    @DeleteMapping("/{versionNo}")
    public Result<Void> delete(@PathVariable("id") Long id,
                               @PathVariable("versionNo") Integer versionNo) {
        fileVersionService.delete(id, versionNo);
        return Result.success();
    }
}
