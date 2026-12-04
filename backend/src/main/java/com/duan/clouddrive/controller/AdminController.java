package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.dto.AdminConfigUpdateRequest;
import com.duan.clouddrive.dto.AdminPasswordRequest;
import com.duan.clouddrive.dto.AdminQuotaRequest;
import com.duan.clouddrive.dto.AdminUserStatusRequest;
import com.duan.clouddrive.service.AdminService;
import com.duan.clouddrive.vo.AdminConfigVO;
import com.duan.clouddrive.vo.AdminDashboardVO;
import com.duan.clouddrive.vo.AdminFileVO;
import com.duan.clouddrive.vo.AdminShareVO;
import com.duan.clouddrive.vo.AdminStatsVO;
import com.duan.clouddrive.vo.AdminUserVO;
import com.duan.clouddrive.vo.OperationLogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理端")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    @Operation(summary = "用户列表")
    @GetMapping("/users")
    public Result<PageResult<AdminUserVO>> users(@RequestParam(required = false) String search,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return Result.success(adminService.listUsers(search, page, size));
    }

    @Operation(summary = "启用/禁用用户")
    @PutMapping("/users/{id}/status")
    public Result<Void> updateUserStatus(@PathVariable Long id,
                                         @Valid @RequestBody AdminUserStatusRequest request) {
        adminService.updateUserStatus(id, request.getStatus());
        return Result.success();
    }

    @Operation(summary = "调整用户配额")
    @PutMapping("/users/{id}/quota")
    public Result<Void> updateUserQuota(@PathVariable Long id,
                                        @Valid @RequestBody AdminQuotaRequest request) {
        adminService.updateUserQuota(id, request.getQuotaBytes());
        return Result.success();
    }

    @Operation(summary = "重置用户密码")
    @PutMapping("/users/{id}/password")
    public Result<Void> resetUserPassword(@PathVariable Long id,
                                          @Valid @RequestBody AdminPasswordRequest request) {
        adminService.resetUserPassword(id, request.getNewPassword());
        return Result.success();
    }

    @Operation(summary = "分享列表")
    @GetMapping("/shares")
    public Result<PageResult<AdminShareVO>> shares(@RequestParam(required = false) Integer status,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size) {
        return Result.success(adminService.listShares(status, keyword, page, size));
    }

    @Operation(summary = "强制取消分享")
    @DeleteMapping("/shares/{id}")
    public Result<Void> cancelShare(@PathVariable Long id) {
        adminService.cancelShare(id);
        return Result.success();
    }

    @Operation(summary = "操作日志列表")
    @GetMapping("/logs")
    public Result<PageResult<OperationLogVO>> logs(@RequestParam(required = false) Long userId,
                                                   @RequestParam(required = false) String module,
                                                   @RequestParam(required = false) String startTime,
                                                   @RequestParam(required = false) String endTime,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size) {
        return Result.success(adminService.listLogs(userId, module, startTime, endTime, page, size));
    }

    @Operation(summary = "全站统计")
    @GetMapping("/stats")
    public Result<AdminStatsVO> stats() {
        return Result.success(adminService.stats());
    }

    @Operation(summary = "数据可视化聚合")
    @GetMapping("/dashboard")
    public Result<AdminDashboardVO> dashboard() {
        return Result.success(adminService.dashboard());
    }

    @Operation(summary = "全站文件下钻")
    @GetMapping("/files")
    public Result<List<AdminFileVO>> files(@RequestParam(required = false) String category,
                                           @RequestParam(required = false) Long sizeMin,
                                           @RequestParam(required = false) Long sizeMax,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Long folderId,
                                           @RequestParam(defaultValue = "50") int limit) {
        return Result.success(adminService.searchFiles(category, sizeMin, sizeMax, keyword, folderId, limit));
    }

    @Operation(summary = "系统配置列表")
    @GetMapping("/configs")
    public Result<List<AdminConfigVO>> configs() {
        return Result.success(adminService.listConfigs());
    }

    @Operation(summary = "批量更新系统配置")
    @PutMapping("/configs")
    public Result<List<AdminConfigVO>> updateConfigs(@RequestBody @Valid List<@Valid AdminConfigUpdateRequest> items) {
        return Result.success(adminService.updateConfigs(items));
    }
}
