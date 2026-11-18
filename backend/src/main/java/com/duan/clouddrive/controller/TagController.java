package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.CreateTagRequest;
import com.duan.clouddrive.dto.UpdateTagRequest;
import com.duan.clouddrive.service.TagService;
import com.duan.clouddrive.vo.TagVO;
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

import java.util.List;

@Tag(name = "标签")
@RestController
@RequestMapping("/api/v1/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    @Operation(summary = "标签列表（含关联文件数）")
    @GetMapping
    public Result<List<TagVO>> list() {
        return Result.success(tagService.list());
    }

    @Operation(summary = "新建标签")
    @PostMapping
    public Result<TagVO> create(@Valid @RequestBody CreateTagRequest request) {
        return Result.success(tagService.create(request));
    }

    @Operation(summary = "编辑标签（重命名/改色）")
    @PutMapping("/{id}")
    public Result<TagVO> update(@PathVariable Long id, @Valid @RequestBody UpdateTagRequest request) {
        return Result.success(tagService.update(id, request));
    }

    @Operation(summary = "删除标签（同时解除全部文件关联）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        tagService.delete(id);
        return Result.success();
    }
}
