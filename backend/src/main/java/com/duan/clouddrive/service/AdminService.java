package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.dto.AdminConfigUpdateRequest;
import com.duan.clouddrive.vo.AdminConfigVO;
import com.duan.clouddrive.vo.AdminDashboardVO;
import com.duan.clouddrive.vo.AdminFileVO;
import com.duan.clouddrive.vo.AdminShareVO;
import com.duan.clouddrive.vo.AdminStatsVO;
import com.duan.clouddrive.vo.AdminUserVO;
import com.duan.clouddrive.vo.OperationLogVO;

import java.util.List;

/**
 * 管理端业务（C6）：用户、分享、操作日志、全站统计、系统配置。
 * 鉴权由 Controller 的 {@code @PreAuthorize("hasRole('ADMIN')")} 统一保证。
 */
public interface AdminService {

    /** 用户列表：search 模糊匹配用户名/昵称，按 id 倒序。 */
    PageResult<AdminUserVO> listUsers(String search, int page, int size);

    /** 启用/禁用用户；禁用时立即失效该用户全部已签发 Token。 */
    void updateUserStatus(Long id, Integer status);

    /** 调整用户总配额。 */
    void updateUserQuota(Long id, Long quotaBytes);

    /** 重置用户密码；重置后该用户全部已签发 Token 立即失效。 */
    void resetUserPassword(Long id, String newPassword);

    /** 分享列表：status 可选，keyword 模糊匹配分享码，按创建时间倒序。 */
    PageResult<AdminShareVO> listShares(Integer status, String keyword, int page, int size);

    /** 强制取消分享（status 置 0）。 */
    void cancelShare(Long id);

    /** 操作日志：userId/module/时间区间可选过滤，按创建时间倒序。 */
    PageResult<OperationLogVO> listLogs(Long userId, String module, String startTime, String endTime, int page, int size);

    /** 全站统计。 */
    AdminStatsVO stats();

    /** 数据可视化聚合（docs/15 数据可用子集）。 */
    AdminDashboardVO dashboard();

    /** 全站文件下钻：按类型组 / 大小 / 目录 / 关键词筛选。 */
    List<AdminFileVO> searchFiles(String category, Long sizeMin, Long sizeMax,
                                  String keyword, Long folderId, int limit);

    /** 系统配置列表。 */
    List<AdminConfigVO> listConfigs();

    /** 批量更新配置（仅更新已存在 config_key，未知 key 忽略），返回更新后的完整配置列表。 */
    List<AdminConfigVO> updateConfigs(List<AdminConfigUpdateRequest> items);
}
