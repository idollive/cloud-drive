package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.RestoreRequest;
import com.duan.clouddrive.service.RecycleService;
import com.duan.clouddrive.vo.RecycleItemVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "回收站")
@RestController
@RequestMapping("/api/v1/recycle")
@RequiredArgsConstructor
public class RecycleController {

    private final RecycleService recycleService;

    @Operation(summary = "回收站列表")
    @GetMapping
    public Result<PageResult<RecycleItemVO>> list(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size) {
        return Result.success(recycleService.list(page, Math.min(size, 100)));
    }

    @Operation(summary = "恢复")
    @PostMapping("/restore")
    public Result<Void> restore(@Valid @RequestBody RestoreRequest request) {
        recycleService.restore(request);
        return Result.success();
    }

    @Operation(summary = "彻底删除")
    @DeleteMapping
    public Result<Void> purge(@Valid @RequestBody RestoreRequest request) {
        recycleService.purge(request);
        return Result.success();
    }

    @Operation(summary = "清空回收站")
    @DeleteMapping("/empty")
    public Result<Void> empty() {
        recycleService.empty();
        return Result.success();
    }
}
