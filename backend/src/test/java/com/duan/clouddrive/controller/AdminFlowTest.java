package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.entity.SysConfig;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.OperationLogMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysConfigMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C6 管理端全链路：用户管理（列表/禁用/配额/重置密码/自操作与鉴权异常）、
 * 分享管理、操作日志、全站统计、系统配置。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminFlowTest {

    private static final String PASSWORD = "abc123456";
    private static final String NEW_PASSWORD = "newPass123";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private ShareLinkMapper shareLinkMapper;
    @Autowired
    private SysConfigMapper sysConfigMapper;
    @Autowired
    private OperationLogMapper operationLogMapper;

    private final List<String> createdUsernames = new ArrayList<>();
    private final List<Long> createdShareIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        List<Long> userIds = new ArrayList<>();
        for (String username : createdUsernames) {
            SysUser user = sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
            if (user != null) {
                userIds.add(user.getId());
            }
            sysUserMapper.delete(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        }
        if (!userIds.isEmpty()) {
            operationLogMapper.delete(Wrappers.<OperationLog>lambdaQuery().in(OperationLog::getUserId, userIds));
        }
        for (Long shareId : createdShareIds) {
            shareLinkMapper.deleteById(shareId);
        }
        createdUsernames.clear();
        createdShareIds.clear();
        // 恢复全局配置，避免影响其他测试
        SysConfig config = sysConfigMapper.selectOne(
                Wrappers.<SysConfig>lambdaQuery().eq(SysConfig::getConfigKey, "register_enabled"));
        if (config != null && !"true".equals(config.getConfigValue())) {
            SysConfig update = new SysConfig();
            update.setId(config.getId());
            update.setConfigValue("true");
            update.setUpdateTime(LocalDateTime.now());
            sysConfigMapper.updateById(update);
        }
    }

    private String uniqueUsername(String prefix) {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        createdUsernames.add(username);
        return username;
    }

    private void register(String username) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "nickname", "测试用户", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private String loginToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    private SysUser byUsername(String username) {
        return sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
    }

    private record AdminFixture(Long id, String username, String token) {
    }

    /** 注册普通账号后直接提升为 ADMIN，再重新登录拿到携带 ADMIN 角色的 Token。 */
    private AdminFixture createAdmin() throws Exception {
        String username = uniqueUsername("adm");
        register(username);
        SysUser user = byUsername(username);
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setRole("ADMIN");
        update.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
        return new AdminFixture(user.getId(), username, loginToken(username, PASSWORD));
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private Long createShare(Long userId, String shareCode) {
        ShareLink share = new ShareLink();
        share.setUserId(userId);
        share.setTargetType(1);
        share.setTargetId(1L);
        share.setShareCode(shareCode);
        share.setPermission("DOWNLOAD");
        share.setMaxDownloads(0);
        share.setDownloadCount(0);
        share.setVisitCount(0);
        share.setStatus(1);
        shareLinkMapper.insert(share);
        createdShareIds.add(share.getId());
        return share.getId();
    }

    private String findConfigValue(JsonNode configs, String key) {
        for (JsonNode node : configs) {
            if (key.equals(node.path("configKey").asText())) {
                return node.path("configValue").asText();
            }
        }
        return null;
    }

    @Test
    @DisplayName("管理端用户：列表/禁用踢下线/配额/重置密码 + 自操作与鉴权异常")
    void adminUserManagementFlow() throws Exception {
        String usernameA = uniqueUsername("ua");
        String usernameB = uniqueUsername("ub");
        register(usernameA);
        register(usernameB);
        String oldTokenA = loginToken(usernameA, PASSWORD);
        SysUser userA = byUsername(usernameA);
        AdminFixture admin = createAdmin();

        // 1. 用户列表：search 命中 A，含管理端所需字段
        mockMvc.perform(get("/api/v1/admin/users").param("search", usernameA).header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(userA.getId().intValue()))
                .andExpect(jsonPath("$.data.records[0].username").value(usernameA))
                .andExpect(jsonPath("$.data.records[0].role").value("USER"))
                .andExpect(jsonPath("$.data.records[0].status").value(1))
                .andExpect(jsonPath("$.data.records[0].quotaBytes").isNumber())
                .andExpect(jsonPath("$.data.records[0].usedBytes").value(0))
                .andExpect(jsonPath("$.data.records[0].createTime").isNotEmpty());

        // 2. 禁用 A：A 旧 Token 立即失效（401 + 20002）
        mockMvc.perform(put("/api/v1/admin/users/" + userA.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(oldTokenA)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20002));

        // 3. 启用 A 后可重新登录
        mockMvc.perform(put("/api/v1/admin/users/" + userA.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(jsonPath("$.code").value(0));
        assertThat(loginToken(usernameA, PASSWORD)).isNotBlank();

        // 4. 调整配额并读回
        mockMvc.perform(put("/api/v1/admin/users/" + userA.getId() + "/quota")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quotaBytes\":1024}"))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/users").param("search", usernameA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.data.records[0].quotaBytes").value(1024));

        // 5. 配额非法（负数）：10001
        mockMvc.perform(put("/api/v1/admin/users/" + userA.getId() + "/quota")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quotaBytes\":-1}"))
                .andExpect(jsonPath("$.code").value(10001));

        // 6. 重置密码：旧密码失败（20001），新密码可登录
        mockMvc.perform(put("/api/v1/admin/users/" + userA.getId() + "/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", usernameA, "password", PASSWORD))))
                .andExpect(jsonPath("$.code").value(20001));
        String newTokenA = loginToken(usernameA, NEW_PASSWORD);
        assertThat(newTokenA).isNotBlank();

        // 7. 不能操作自己：20009
        mockMvc.perform(put("/api/v1/admin/users/" + admin.id() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(jsonPath("$.code").value(20009));

        // 8. 用户不存在：20004
        mockMvc.perform(put("/api/v1/admin/users/999999999/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(jsonPath("$.code").value(20004));

        // 9. 普通用户访问管理端：403 + 20003
        mockMvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, bearer(newTokenA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(20003));
    }

    @Test
    @DisplayName("管理端分享/日志/统计：关键词过滤、用户名回填、强制取消、字段齐全")
    void adminShareLogAndStatsFlow() throws Exception {
        String username = uniqueUsername("us");
        register(username);
        SysUser user = byUsername(username);
        String shareCode = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        Long shareId = createShare(user.getId(), shareCode);
        AdminFixture admin = createAdmin();

        // 1. 分享列表：keyword 精确命中 + 分享者用户名回填
        mockMvc.perform(get("/api/v1/admin/shares").param("keyword", shareCode)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(shareId.intValue()))
                .andExpect(jsonPath("$.data.records[0].shareCode").value(shareCode))
                .andExpect(jsonPath("$.data.records[0].userId").value(user.getId().intValue()))
                .andExpect(jsonPath("$.data.records[0].username").value(username))
                .andExpect(jsonPath("$.data.records[0].hasExtractCode").value(false))
                .andExpect(jsonPath("$.data.records[0].status").value(1))
                .andExpect(jsonPath("$.data.records[0].visitCount").value(0))
                .andExpect(jsonPath("$.data.records[0].targetType").value(1))
                .andExpect(jsonPath("$.data.records[0].shareUrl").isNotEmpty());

        // 1.1 过期分享在管理端列表归一为 status=2（不再由前端补算）
        ShareLink expiring = shareLinkMapper.selectById(shareId);
        expiring.setExpireTime(LocalDateTime.now().minusMinutes(1));
        shareLinkMapper.updateById(expiring);
        mockMvc.perform(get("/api/v1/admin/shares").param("keyword", shareCode)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.data.records[0].status").value(2));
        ShareLink revive = shareLinkMapper.selectById(shareId);
        revive.setExpireTime(null);
        shareLinkMapper.updateById(revive);

        // 2. 全站统计字段齐全且非空
        mockMvc.perform(get("/api/v1/admin/stats").header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userCount").isNumber())
                .andExpect(jsonPath("$.data.fileCount").isNumber())
                .andExpect(jsonPath("$.data.fileSizeTotal").isNumber())
                .andExpect(jsonPath("$.data.shareCount").isNumber())
                .andExpect(jsonPath("$.data.activeShareCount").isNumber())
                .andExpect(jsonPath("$.data.downloadCountTotal").isNumber())
                .andExpect(jsonPath("$.data.logCount").isNumber());

        // 3. 强制取消分享 → status 置 0
        mockMvc.perform(delete("/api/v1/admin/shares/" + shareId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/shares").param("keyword", shareCode)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.data.records[0].status").value(0));

        // 4. 分享不存在：40001
        mockMvc.perform(delete("/api/v1/admin/shares/999999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.code").value(40001));

        // 5. 操作日志：按操作人过滤，最新一条是 share_cancel，用户名回填
        mockMvc.perform(get("/api/v1/admin/logs").param("userId", String.valueOf(admin.id()))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").isNumber())
                .andExpect(jsonPath("$.data.records[0].action").value("share_cancel"))
                .andExpect(jsonPath("$.data.records[0].module").value("admin"))
                .andExpect(jsonPath("$.data.records[0].username").value(admin.username()));
    }

    @Test
    @DisplayName("管理端配置：读取列表/批量更新/未知 key 忽略/参数非法")
    void adminConfigFlow() throws Exception {
        AdminFixture admin = createAdmin();

        MvcResult listResult = mockMvc.perform(get("/api/v1/admin/configs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isArray())
                .andReturn();
        JsonNode initial = objectMapper.readTree(listResult.getResponse().getContentAsString()).path("data");
        assertThat(findConfigValue(initial, "register_enabled")).isEqualTo("true");

        // 批量更新：已知 key 生效，未知 key 忽略（不报错、不新增）
        mockMvc.perform(put("/api/v1/admin/configs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"configKey\":\"register_enabled\",\"configValue\":\"false\"},"
                                + "{\"configKey\":\"unknown_key_xyz\",\"configValue\":\"1\"}]"))
                .andExpect(jsonPath("$.code").value(0));

        MvcResult afterResult = mockMvc.perform(get("/api/v1/admin/configs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andReturn();
        JsonNode updated = objectMapper.readTree(afterResult.getResponse().getContentAsString()).path("data");
        assertThat(findConfigValue(updated, "register_enabled")).isEqualTo("false");
        assertThat(findConfigValue(updated, "unknown_key_xyz")).isNull();

        // 空列表：10001（异常分支）
        mockMvc.perform(put("/api/v1/admin/configs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[]"))
                .andExpect(jsonPath("$.code").value(10001));

        // 恢复默认值
        mockMvc.perform(put("/api/v1/admin/configs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"configKey\":\"register_enabled\",\"configValue\":\"true\"}]"))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("数据可视化：管理端聚合结构完整、用户端概览按本人过滤")
    void dashboardOverviewFlow() throws Exception {
        AdminFixture admin = createAdmin();
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.kpi.userCount").isNumber())
                .andExpect(jsonPath("$.data.kpi.fileCount").isNumber())
                .andExpect(jsonPath("$.data.kpi.fileSizeTotal").isNumber())
                .andExpect(jsonPath("$.data.uploadTrend.length()").value(30))
                .andExpect(jsonPath("$.data.downloadTrend.length()").value(30))
                .andExpect(jsonPath("$.data.typeDistribution").isArray())
                .andExpect(jsonPath("$.data.topFolders").isArray())
                .andExpect(jsonPath("$.data.topFiles").isArray())
                .andExpect(jsonPath("$.data.sizeDistribution.length()").value(5))
                .andExpect(jsonPath("$.data.shareStatus.length()").value(5))
                .andExpect(jsonPath("$.data.topShares").isArray())
                .andExpect(jsonPath("$.data.anomalies").isArray())
                .andExpect(jsonPath("$.data.userUsage").isArray())
                .andExpect(jsonPath("$.data.recycle.retentionDays").isNumber());

        // 全站文件下钻：类型组筛选返回数组
        mockMvc.perform(get("/api/v1/admin/files").param("category", "文档").param("limit", "5")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isArray());

        String username = uniqueUsername("ov");
        register(username);
        String token = loginToken(username, PASSWORD);
        mockMvc.perform(get("/api/v1/users/me/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.usedBytes").isNumber())
                .andExpect(jsonPath("$.data.quotaBytes").isNumber())
                .andExpect(jsonPath("$.data.retentionDays").isNumber())
                .andExpect(jsonPath("$.data.typeDistribution").isArray())
                .andExpect(jsonPath("$.data.uploadTrend.length()").value(7))
                .andExpect(jsonPath("$.data.shareTrend.length()").value(7))
                .andExpect(jsonPath("$.data.activities").isArray())
                .andExpect(jsonPath("$.data.shareStatus.length()").value(5))
                .andExpect(jsonPath("$.data.recommendations").isArray())
                .andExpect(jsonPath("$.data.activeUploads").isArray())
                .andExpect(jsonPath("$.data.failedUploads").isArray());

        // 普通用户不能访问管理端聚合
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());
    }
}
