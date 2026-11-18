package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.SetFileTagsRequest;
import com.duan.clouddrive.service.TagService;
import com.duan.clouddrive.vo.TagVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "文件标签")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileTagController {

    private final TagService tagService;

    @Operation(summary = "设置文件标签（覆盖式，去重后最多 10 个）")
    @PutMapping("/{id}/tags")
    public Result<List<TagVO>> setTags(@PathVariable Long id, @Valid @RequestBody SetFileTagsRequest request) {
        return Result.success(tagService.setFileTags(id, request));
    }
}
