package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.CreateShareRequest;
import com.duan.clouddrive.service.ShareService;
import com.duan.clouddrive.vo.ShareDetailVO;
import com.duan.clouddrive.vo.ShareVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分享管理接口（需登录，C1/C2）。
 */
@Tag(name = "分享")
@RestController
@RequestMapping("/api/v1/shares")
@RequiredArgsConstructor
public class ShareController {

    private final ShareService shareService;

    @Operation(summary = "创建分享")
    @PostMapping
    public Result<ShareVO> create(@Valid @RequestBody CreateShareRequest request) {
        return Result.success(shareService.create(request));
    }

    @Operation(summary = "我的分享（分页）")
    @GetMapping
    public Result<PageResult<ShareVO>> list(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return Result.success(shareService.list(page, Math.min(size, 100)));
    }

    @Operation(summary = "分享详情（含最近访问日志）")
    @GetMapping("/{id}")
    public Result<ShareDetailVO> detail(@PathVariable Long id) {
        return Result.success(shareService.detail(id));
    }

    @Operation(summary = "取消分享")
    @DeleteMapping("/{id}")
    public Result<Void> cancel(@PathVariable Long id) {
        shareService.cancel(id);
        return Result.success();
    }

    @Operation(summary = "删除已过期/已取消的分享（移入回收站）")
    @DeleteMapping("/{id}/recycle")
    public Result<Void> delete(@PathVariable Long id) {
        shareService.delete(id);
        return Result.success();
    }
}
