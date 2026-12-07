package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.LockTokenRequest;
import com.duan.clouddrive.dto.SaveDraftRequest;
import com.duan.clouddrive.service.FileEditService;
import com.duan.clouddrive.vo.EditSessionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 在线编辑会话接口：编辑锁与草稿。 */
@Tag(name = "在线编辑会话")
@RestController
@RequestMapping("/api/v1/files/{id}/edit")
@RequiredArgsConstructor
public class FileEditController {

    private final FileEditService fileEditService;

    @Operation(summary = "打开编辑会话（获取编辑锁与可恢复草稿）")
    @PostMapping("/open")
    public Result<EditSessionVO> open(@PathVariable("id") Long id) {
        return Result.success(fileEditService.open(id));
    }

    @Operation(summary = "续租编辑锁")
    @PostMapping("/renew")
    public Result<Void> renew(@PathVariable("id") Long id, @Valid @RequestBody LockTokenRequest request) {
        fileEditService.renew(id, request.getLockToken());
        return Result.success();
    }

    @Operation(summary = "关闭编辑会话（释放编辑锁）")
    @PostMapping("/close")
    public Result<Void> close(@PathVariable("id") Long id, @Valid @RequestBody LockTokenRequest request) {
        fileEditService.close(id, request.getLockToken());
        return Result.success();
    }

    @Operation(summary = "保存编辑草稿（自动保存，不生成版本）")
    @PutMapping("/draft")
    public Result<Map<String, Object>> saveDraft(@PathVariable("id") Long id,
                                                 @Valid @RequestBody SaveDraftRequest request) {
        String savedAt = fileEditService.saveDraft(id, request.getLockToken(),
                request.getBaseVersion(), request.getContent());
        return Result.success(Map.of("savedAt", savedAt));
    }

    @Operation(summary = "删除编辑草稿（忽略草稿）")
    @DeleteMapping("/draft")
    public Result<Void> deleteDraft(@PathVariable("id") Long id) {
        fileEditService.deleteDraft(id);
        return Result.success();
    }
}
