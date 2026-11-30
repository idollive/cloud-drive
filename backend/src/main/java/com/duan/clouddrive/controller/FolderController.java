package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.CreateFolderRequest;
import com.duan.clouddrive.dto.MoveFolderRequest;
import com.duan.clouddrive.dto.RenameRequest;
import com.duan.clouddrive.service.BundleService;
import com.duan.clouddrive.service.FolderService;
import com.duan.clouddrive.vo.BreadcrumbVO;
import com.duan.clouddrive.vo.FolderVO;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "文件夹")
@RestController
@RequestMapping("/api/v1/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;
    private final BundleService bundleService;

    @Operation(summary = "目录树")
    @GetMapping("/tree")
    public Result<List<FolderVO>> tree() {
        return Result.success(folderService.tree());
    }

    @Operation(summary = "面包屑")
    @GetMapping("/{id}/breadcrumb")
    public Result<List<BreadcrumbVO>> breadcrumb(@PathVariable Long id) {
        return Result.success(folderService.breadcrumb(id));
    }

    @Operation(summary = "新建文件夹")
    @PostMapping
    public Result<FolderVO> create(@Valid @RequestBody CreateFolderRequest request) {
        return Result.success(folderService.create(request));
    }

    @Operation(summary = "重命名文件夹")
    @PutMapping("/{id}/rename")
    public Result<FolderVO> rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request) {
        return Result.success(folderService.rename(id, request.getName()));
    }

    @Operation(summary = "移动文件夹")
    @PutMapping("/{id}/move")
    public Result<FolderVO> move(@PathVariable Long id, @Valid @RequestBody MoveFolderRequest request) {
        return Result.success(folderService.move(id, request.getParentId()));
    }

    @Operation(summary = "删除文件夹（递归）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        folderService.delete(id);
        return Result.success();
    }

    @Operation(summary = "文件夹打包下载（ZIP）")
    @GetMapping("/{id}/download/zip")
    public void downloadZip(@PathVariable Long id, HttpServletResponse response) throws IOException {
        String name = bundleService.folderZipName(id);
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8).build().toString());
        bundleService.writeFolderZip(id, response.getOutputStream());
    }
}
