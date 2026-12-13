package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.RedisKeys;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.entity.ShareAccessLog;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.OperationLogMapper;
import com.duan.clouddrive.mapper.ShareAccessLogMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.service.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C1/C2/C3 分享后端集成测试：创建/列表/详情、提取码与锁定、票据、预览/下载、下载次数限制、
 * 文件夹游客上传、权限与越权防护。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ShareFlowTest {

    private static final String PASSWORD = "abc123456";
    private static final String IP = "127.0.0.1";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private FileInfoMapper fileInfoMapper;
    @Autowired
    private FolderMapper folderMapper;
    @Autowired
    private ShareLinkMapper shareLinkMapper;
    @Autowired
    private ShareAccessLogMapper shareAccessLogMapper;
    @Autowired
    private OperationLogMapper operationLogMapper;
    @Autowired
    private StorageService storageService;
    @Autowired
    private AppProperties appProperties;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> shareIds = new ArrayList<>();
    private final List<String> shareCodes = new ArrayList<>();
    private final List<String> uploadedObjectKeys = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (String code : shareCodes) {
            redisTemplate.delete(RedisKeys.SHARE_VERIFY_FAIL + code + ":" + IP);
            redisTemplate.delete(RedisKeys.SHARE_VERIFY_LOCK + code + ":" + IP);
        }
        for (Long shareId : shareIds) {
            shareAccessLogMapper.delete(Wrappers.<ShareAccessLog>lambdaQuery()
                    .eq(ShareAccessLog::getShareId, shareId));
        }
        for (Long userId : userIds) {
            shareLinkMapper.delete(Wrappers.<ShareLink>lambdaQuery().eq(ShareLink::getUserId, userId));
            fileInfoMapper.delete(Wrappers.<FileInfo>lambdaQuery().eq(FileInfo::getUserId, userId));
            folderMapper.delete(Wrappers.<Folder>lambdaQuery().eq(Folder::getUserId, userId));
            operationLogMapper.delete(Wrappers.<OperationLog>lambdaQuery().eq(OperationLog::getUserId, userId));
        }
        for (String objectKey : uploadedObjectKeys) {
            try {
                if (fileInfoMapper.countAnyByObjectKey(objectKey) == 0) {
                    storageService.delete(objectKey);
                }
            } catch (Exception ignored) {
                // 清理失败不影响测试结论
            }
        }
        for (Long userId : userIds) {
            sysUserMapper.deleteById(userId);
        }
        userIds.clear();
        shareIds.clear();
        shareCodes.clear();
        uploadedObjectKeys.clear();
    }

    // ------------------------------------------------------------------
    // 用例
    // ------------------------------------------------------------------

    @Test
    @DisplayName("创建分享→我的分享→详情→过期状态→跨用户不可见→参数校验")
    void createListDetailAndValidation() throws Exception {
        UserSession owner = newUser();
        UserSession other = newUser();
        FileInfo file = insertFile(owner.userId(), 0L, "报告-" + suffix() + ".txt", 2048L);
        FileInfo otherFile = insertFile(other.userId(), 0L, "别人的-" + suffix() + ".txt", 100L);

        Map<String, Object> body = shareBody(1, file.getId(), "DOWNLOAD");
        body.put("extractCode", "1234");
        body.put("expireDays", 7);
        body.put("maxDownloads", 2);
        JsonNode created = postJson(owner.token(), "/api/v1/shares", body);
        assertThat(created.path("code").asInt()).as(created.toString()).isZero();
        JsonNode data = created.path("data");
        long shareId = data.path("id").asLong();
        String shareCode = data.path("shareCode").asText();
        trackShare(shareId, shareCode);
        assertThat(shareCode).hasSize(8);
        assertThat(data.path("shareUrl").asText()).endsWith(shareCode);
        assertThat(data.path("hasExtractCode").asBoolean()).isTrue();
        assertThat(data.path("fileName").asText()).isEqualTo(file.getName());
        assertThat(data.path("permission").asText()).isEqualTo("DOWNLOAD");
        assertThat(data.path("status").asInt()).isEqualTo(1);
        assertThat(data.path("expireTime").asText()).isNotBlank();

        JsonNode list = getJson(owner.token(), "/api/v1/shares?page=1&size=10");
        assertThat(list.path("code").asInt()).isZero();
        assertThat(list.path("data").path("total").asLong()).isGreaterThanOrEqualTo(1);
        boolean found = false;
        for (JsonNode record : list.path("data").path("records")) {
            if (record.path("id").asLong() == shareId) {
                found = true;
            }
        }
        assertThat(found).isTrue();

        JsonNode detail = getJson(owner.token(), "/api/v1/shares/" + shareId);
        assertThat(detail.path("code").asInt()).isZero();
        assertThat(detail.path("data").path("recentLogs").isArray()).isTrue();

        // 跨用户按不存在处理
        assertThat(getJson(other.token(), "/api/v1/shares/" + shareId).path("code").asInt()).isEqualTo(40001);

        // 参数校验
        Map<String, Object> badCode = shareBody(1, file.getId(), "DOWNLOAD");
        badCode.put("extractCode", "12a4");
        assertThat(postJson(owner.token(), "/api/v1/shares", badCode).path("code").asInt()).isEqualTo(10001);

        Map<String, Object> badDays = shareBody(1, file.getId(), "DOWNLOAD");
        badDays.put("expireDays", 31);
        assertThat(postJson(owner.token(), "/api/v1/shares", badDays).path("code").asInt()).isEqualTo(10001);

        Map<String, Object> badMax = shareBody(1, file.getId(), "DOWNLOAD");
        badMax.put("maxDownloads", -1);
        assertThat(postJson(owner.token(), "/api/v1/shares", badMax).path("code").asInt()).isEqualTo(10001);

        Map<String, Object> badPermission = shareBody(1, file.getId(), "SHARE_ALL");
        assertThat(postJson(owner.token(), "/api/v1/shares", badPermission).path("code").asInt()).isEqualTo(10001);

        // 目标不存在 / 不属于当前用户 / 类型不匹配
        assertThat(postJson(owner.token(), "/api/v1/shares", shareBody(1, 999999999L, "PREVIEW"))
                .path("code").asInt()).isEqualTo(30001);
        assertThat(postJson(owner.token(), "/api/v1/shares", shareBody(1, otherFile.getId(), "PREVIEW"))
                .path("code").asInt()).isEqualTo(30001);
        assertThat(postJson(owner.token(), "/api/v1/shares", shareBody(2, 999999999L, "PREVIEW"))
                .path("code").asInt()).isEqualTo(30004);
        // 文件分享不允许 UPLOAD 权限
        assertThat(postJson(owner.token(), "/api/v1/shares", shareBody(1, file.getId(), "UPLOAD"))
                .path("code").asInt()).isEqualTo(40005);

        // 分享不存在
        assertThat(getJson(null, "/api/v1/s/NOTEXIST").path("code").asInt()).isEqualTo(40001);

        // 有效期已过：公开访问 40003，我的分享中 status=2
        ShareLink expired = shareLinkMapper.selectById(shareId);
        expired.setExpireTime(LocalDateTime.now().minusMinutes(1));
        shareLinkMapper.updateById(expired);
        assertThat(getJson(null, "/api/v1/s/" + shareCode).path("code").asInt()).isEqualTo(40003);
        assertThat(getJson(owner.token(), "/api/v1/shares/" + shareId).path("data").path("status").asInt())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("提取码错误 5 次后锁定→锁定期内正确码也被拒→解锁后 verify 拿票据→票据校验")
    void extractCodeLockAndTicket() throws Exception {
        UserSession owner = newUser();
        FileInfo file = insertFile(owner.userId(), 0L, "锁测试-" + suffix() + ".txt", 512L);
        Map<String, Object> body = shareBody(1, file.getId(), "DOWNLOAD");
        body.put("extractCode", "8888");
        JsonNode created = postJson(owner.token(), "/api/v1/shares", body);
        assertThat(created.path("code").asInt()).isZero();
        long shareId = created.path("data").path("id").asLong();
        String code = created.path("data").path("shareCode").asText();
        trackShare(shareId, code);

        JsonNode meta = getJson(null, "/api/v1/s/" + code);
        assertThat(meta.path("code").asInt()).isZero();
        assertThat(meta.path("data").path("needExtractCode").asBoolean()).isTrue();
        // E5：验码前只暴露 needExtractCode 与分享者昵称，不泄露目标元数据
        assertThat(meta.path("data").path("fileName").isMissingNode()).isTrue();
        assertThat(meta.path("data").path("fileSize").isMissingNode()).isTrue();
        assertThat(meta.path("data").path("expireTime").isMissingNode()).isTrue();
        assertThat(meta.path("data").path("targetType").isMissingNode()).isTrue();
        assertThat(meta.path("data").path("permission").isMissingNode()).isTrue();
        assertThat(meta.path("data").path("ownerNickname").asText()).isNotBlank();

        String verifyUrl = "/api/v1/s/" + code + "/verify";
        for (int i = 1; i <= 5; i++) {
            assertThat(postJson(null, verifyUrl, Map.of("extractCode", "0000")).path("code").asInt())
                    .as("第 %s 次错误提取码", i).isEqualTo(40002);
        }
        // 第 6 次触发锁定
        assertThat(postJson(null, verifyUrl, Map.of("extractCode", "0000")).path("code").asInt()).isEqualTo(40006);
        // 锁定期内正确提取码同样被拒
        assertThat(postJson(null, verifyUrl, Map.of("extractCode", "8888")).path("code").asInt()).isEqualTo(40006);

        // 模拟锁定到期
        redisTemplate.delete(RedisKeys.SHARE_VERIFY_LOCK + code + ":" + IP);
        redisTemplate.delete(RedisKeys.SHARE_VERIFY_FAIL + code + ":" + IP);

        JsonNode verified = postJson(null, verifyUrl, Map.of("extractCode", "8888"));
        assertThat(verified.path("code").asInt()).as(verified.toString()).isZero();
        String ticket = verified.path("data").path("accessToken").asText();
        assertThat(ticket).isNotBlank();
        assertThat(verified.path("data").path("expiresIn").asInt()).isEqualTo(1800);

        // Header 验票后返回完整元数据；Header + JSON 返回签名 URL，旧 query 仍兼容 302
        MvcResult fullMetaResult = mockMvc.perform(get("/api/v1/s/" + code)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ticket))
                .andExpect(status().isOk()).andReturn();
        assertThat(readJson(fullMetaResult).path("data").path("fileName").asText()).isEqualTo(file.getName());
        MvcResult jsonPreviewResult = mockMvc.perform(get("/api/v1/s/" + code + "/preview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ticket)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(status().isOk()).andReturn();
        JsonNode jsonPreview = readJson(jsonPreviewResult);
        assertThat(jsonPreview.path("code").asInt()).isZero();
        assertThat(jsonPreview.path("data").path("url").asText()).startsWith("http");
        assertThat(jsonPreview.path("data").path("expireSeconds").asInt()).isEqualTo(300);

        // 票据校验：缺票据/错票据 40002，正确票据可预览
        assertThat(getJson(null, "/api/v1/s/" + code + "/preview").path("code").asInt()).isEqualTo(40002);
        assertThat(getJson(null, "/api/v1/s/" + code + "/preview?accessToken=invalid").path("code").asInt())
                .isEqualTo(40002);
        mockMvc.perform(get("/api/v1/s/" + code + "/preview?accessToken=" + ticket))
                .andExpect(status().isFound());
        // 文件分享不允许列目录
        assertThat(getJson(null, "/api/v1/s/" + code + "/items?accessToken=" + ticket).path("code").asInt())
                .isEqualTo(40005);

        // 统计：访问次数与访问日志
        JsonNode detail = getJson(owner.token(), "/api/v1/shares/" + shareId);
        assertThat(detail.path("data").path("visitCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(detail.path("data").path("recentLogs").size()).isGreaterThan(0);
        boolean failLogged = false;
        for (JsonNode logItem : detail.path("data").path("recentLogs")) {
            if ("VIEW".equals(logItem.path("action").asText()) && logItem.path("success").asInt() == 0) {
                failLogged = true;
            }
        }
        assertThat(failLogged).isTrue();
        // 审查修复：访问日志中的访客 IP 脱敏（IPv4 保留前三段）
        for (JsonNode logItem : detail.path("data").path("recentLogs")) {
            String ip = logItem.path("visitorIp").asText();
            assertThat(ip).as("访客 IP 需脱敏: %s", ip).isEqualTo("127.0.0.*");
        }
    }

    @Test
    @DisplayName("下载次数限制：两次 302、第三次 40004；无提取码免票据；统计正确")
    void downloadLimitAndPreview() throws Exception {
        UserSession owner = newUser();
        FileInfo file = insertFile(owner.userId(), 0L, "限次-" + suffix() + ".txt", 300L);
        Map<String, Object> body = shareBody(1, file.getId(), "DOWNLOAD");
        body.put("maxDownloads", 2);
        JsonNode created = postJson(owner.token(), "/api/v1/shares", body);
        assertThat(created.path("code").asInt()).isZero();
        long shareId = created.path("data").path("id").asLong();
        String code = created.path("data").path("shareCode").asText();
        trackShare(shareId, code);
        assertThat(created.path("data").path("hasExtractCode").asBoolean()).isFalse();

        String downloadUrl = "/api/v1/s/" + code + "/download";
        mockMvc.perform(get(downloadUrl)).andExpect(status().isFound());
        mockMvc.perform(get(downloadUrl)).andExpect(status().isFound());
        JsonNode third = getJson(null, downloadUrl);
        assertThat(third.path("code").asInt()).as(third.toString()).isEqualTo(40004);

        // 三种权限均允许在线预览
        mockMvc.perform(get("/api/v1/s/" + code + "/preview")).andExpect(status().isFound());

        JsonNode detail = getJson(owner.token(), "/api/v1/shares/" + shareId);
        assertThat(detail.path("data").path("downloadCount").asInt()).isEqualTo(2);
        boolean downloadLogged = false;
        for (JsonNode logItem : detail.path("data").path("recentLogs")) {
            if ("DOWNLOAD".equals(logItem.path("action").asText()) && logItem.path("success").asInt() == 1) {
                downloadLogged = true;
            }
        }
        assertThat(downloadLogged).isTrue();
    }

    @Test
    @DisplayName("文件夹 UPLOAD 分享：游客上传进入分享者目录、配额增长、DOWNLOAD 分享拒绝上传、取消后 40003")
    void folderShareGuestUpload() throws Exception {
        UserSession owner = newUser();
        long folderId = createFolder(owner.token(), 0L, "分享目录-" + suffix());
        long usedBefore = sysUserMapper.selectById(owner.userId()).getUsedBytes();
        JsonNode meta = postJson(owner.token(), "/api/v1/shares", shareBody(2, folderId, "UPLOAD"));
        assertThat(meta.path("code").asInt()).isZero();
        long shareId = meta.path("data").path("id").asLong();
        String code = meta.path("data").path("shareCode").asText();
        trackShare(shareId, code);

        JsonNode publicMeta = getJson(null, "/api/v1/s/" + code);
        assertThat(publicMeta.path("code").asInt()).isZero();
        assertThat(publicMeta.path("data").path("targetType").asInt()).isEqualTo(2);
        assertThat(publicMeta.path("data").path("permission").asText()).isEqualTo("UPLOAD");
        assertThat(publicMeta.path("data").path("needExtractCode").asBoolean()).isFalse();
        // 文件夹分享无文件大小（null 字段不序列化）
        assertThat(publicMeta.path("data").path("fileSize").isMissingNode()).isTrue();

        assertThat(getJson(null, "/api/v1/s/" + code + "/items").path("data").size()).isZero();

        String guestName = "guest-" + suffix() + ".txt";
        byte[] content = ("guest upload content " + guestName).getBytes(StandardCharsets.UTF_8);
        MockMultipartFile multipartFile = new MockMultipartFile("file", guestName, "text/plain", content);
        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/s/" + code + "/upload").file(multipartFile))
                .andReturn();
        JsonNode uploaded = readJson(uploadResult);
        assertThat(uploaded.path("code").asInt()).as(uploaded.toString()).isZero();
        assertThat(uploaded.path("data").path("name").asText()).isEqualTo(guestName);
        assertThat(uploaded.path("data").path("size").asLong()).isEqualTo(content.length);
        assertThat(uploaded.path("data").path("fileId").asLong()).isPositive();
        uploadedObjectKeys.add(objectKeyOf(content));

        JsonNode items = getJson(null, "/api/v1/s/" + code + "/items");
        assertThat(items.path("data").size()).isEqualTo(1);
        assertThat(items.path("data").get(0).path("name").asText()).isEqualTo(guestName);
        assertThat(items.path("data").get(0).path("isFolder").asBoolean()).isFalse();

        // 出现在分享者目录（文件列表按创建时间倒序，新上传排第一）
        JsonNode files = getJson(owner.token(), "/api/v1/files?folderId=" + folderId + "&page=1&size=10");
        assertThat(files.path("code").asInt()).isZero();
        assertThat(files.path("data").path("records").get(0).path("name").asText()).isEqualTo(guestName);
        long usedAfter = sysUserMapper.selectById(owner.userId()).getUsedBytes();
        assertThat(usedAfter - usedBefore).isEqualTo(content.length);

        // 审查修复：游客投递同时写入初始版本记录（v1），版本列表可直接查看
        long guestFileId = uploaded.path("data").path("fileId").asLong();
        JsonNode versions = getJson(owner.token(), "/api/v1/files/" + guestFileId + "/versions");
        assertThat(versions.path("code").asInt()).as(versions.toString()).isZero();
        assertThat(versions.path("data").size()).isEqualTo(1);
        assertThat(versions.path("data").get(0).path("versionNo").asInt()).isEqualTo(1);
        assertThat(versions.path("data").get(0).path("size").asLong()).isEqualTo(content.length);

        // DOWNLOAD 权限的文件夹分享不接受上传
        JsonNode downloadShare = postJson(owner.token(), "/api/v1/shares", shareBody(2, folderId, "DOWNLOAD"));
        assertThat(downloadShare.path("code").asInt()).isZero();
        long downloadShareId = downloadShare.path("data").path("id").asLong();
        String downloadCode = downloadShare.path("data").path("shareCode").asText();
        trackShare(downloadShareId, downloadCode);
        MockMultipartFile another = new MockMultipartFile("file", "another.txt", "text/plain",
                "x".getBytes(StandardCharsets.UTF_8));
        JsonNode denied = readJson(mockMvc.perform(multipart("/api/v1/s/" + downloadCode + "/upload").file(another))
                .andReturn());
        assertThat(denied.path("code").asInt()).isEqualTo(40005);

        // E6：游客投递服务端拒绝可执行扩展名（不能只靠前端 accept）
        for (String forbiddenName : List.of("evil.sh", "evil.exe")) {
            MockMultipartFile forbidden = new MockMultipartFile("file", forbiddenName, "application/octet-stream",
                    "echo blocked".getBytes(StandardCharsets.UTF_8));
            JsonNode rejected = readJson(mockMvc.perform(multipart("/api/v1/s/" + code + "/upload").file(forbidden))
                    .andReturn());
            assertThat(rejected.path("code").asInt()).isEqualTo(10001);
        }

        // 取消分享后：公开访问 40003，详情 status=0
        mockMvc.perform(delete("/api/v1/shares/" + shareId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk());
        assertThat(getJson(null, "/api/v1/s/" + code).path("code").asInt()).isEqualTo(40003);
        assertThat(getJson(owner.token(), "/api/v1/shares/" + shareId).path("data").path("status").asInt())
                .isZero();
    }

    @Test
    @DisplayName("文件夹分享条目与跨目录越权防护；PREVIEW 分享不允许下载")
    void folderItemsAndCrossFolderGuard() throws Exception {
        UserSession owner = newUser();
        UserSession other = newUser();
        long folderA = createFolder(owner.token(), 0L, "A-" + suffix());
        long folderB = createFolder(owner.token(), 0L, "B-" + suffix());
        createFolder(owner.token(), folderA, "子目录-" + suffix());
        FileInfo inA = insertFile(owner.userId(), folderA, "a-" + suffix() + ".txt", 100L);
        insertFile(owner.userId(), folderB, "b-" + suffix() + ".txt", 200L);
        FileInfo otherFile = insertFile(other.userId(), 0L, "secret-" + suffix() + ".txt", 300L);

        JsonNode created = postJson(owner.token(), "/api/v1/shares", shareBody(2, folderA, "PREVIEW"));
        assertThat(created.path("code").asInt()).isZero();
        long shareId = created.path("data").path("id").asLong();
        String code = created.path("data").path("shareCode").asText();
        trackShare(shareId, code);

        JsonNode items = getJson(null, "/api/v1/s/" + code + "/items");
        assertThat(items.path("code").asInt()).isZero();
        assertThat(items.path("data").size()).isEqualTo(2);
        // 文件夹在前、文件在后
        assertThat(items.path("data").get(0).path("isFolder").asBoolean()).isTrue();
        assertThat(items.path("data").get(1).path("isFolder").asBoolean()).isFalse();
        assertThat(items.path("data").get(1).path("name").asText()).isEqualTo(inA.getName());

        // 目标文件夹内文件可预览
        mockMvc.perform(get("/api/v1/s/" + code + "/preview?fileId=" + inA.getId()))
                .andExpect(status().isFound());
        // 分享者其它目录文件、他人文件：按不存在处理
        assertThat(getJson(null, "/api/v1/s/" + code + "/preview?fileId=" + 999999999L).path("code").asInt())
                .isEqualTo(30001);
        assertThat(getJson(null, "/api/v1/s/" + code + "/preview?fileId=" + otherFile.getId()).path("code").asInt())
                .isEqualTo(30001);
        // PREVIEW 分享不允许下载
        assertThat(getJson(null, "/api/v1/s/" + code + "/download").path("code").asInt()).isEqualTo(40005);
    }

    @Test
    @DisplayName("防盗链：配置 Referer 白名单后，非白名单来源预览/下载返回 40005，白名单子域与空 Referer 放行")
    void refererWhitelistGuard() throws Exception {
        UserSession owner = newUser();
        FileInfo file = insertFile(owner.userId(), 0L, "防盗链-" + suffix() + ".txt", 128L);
        JsonNode created = postJson(owner.token(), "/api/v1/shares", shareBody(1, file.getId(), "DOWNLOAD"));
        assertThat(created.path("code").asInt()).isZero();
        String code = created.path("data").path("shareCode").asText();
        trackShare(created.path("data").path("id").asLong(), code);
        List<String> original = appProperties.getShare().getRefererWhitelist();
        try {
            appProperties.getShare().setRefererWhitelist(new ArrayList<>(List.of("example.com")));
            // 非白名单来源：预览与下载均拒绝
            assertThat(getJsonWithReferer("/api/v1/s/" + code + "/download", "http://evil.test/x").path("code").asInt())
                    .isEqualTo(40005);
            assertThat(getJsonWithReferer("/api/v1/s/" + code + "/preview", "http://evil.test/x").path("code").asInt())
                    .isEqualTo(40005);
            // 白名单精确命中 / 子域命中：302
            mockMvc.perform(get("/api/v1/s/" + code + "/download").header(HttpHeaders.REFERER, "http://example.com/page"))
                    .andExpect(status().isFound());
            mockMvc.perform(get("/api/v1/s/" + code + "/download").header(HttpHeaders.REFERER, "http://dl.example.com/page"))
                    .andExpect(status().isFound());
            // 无 Referer（直接打开链接）放行
            mockMvc.perform(get("/api/v1/s/" + code + "/download")).andExpect(status().isFound());
        } finally {
            appProperties.getShare().setRefererWhitelist(new ArrayList<>(original == null ? List.of() : original));
        }
    }

    private JsonNode getJsonWithReferer(String url, String referer) throws Exception {
        return readJson(mockMvc.perform(get(url).header(HttpHeaders.REFERER, referer)).andReturn());
    }

    @Test
    @DisplayName("已取消/已过期分享可删除进回收站、可恢复，活跃分享不可删除")
    void deleteShareToRecycle() throws Exception {
        UserSession owner = newUser();
        FileInfo file = insertFile(owner.userId(), 0L, "回收-" + suffix() + ".txt", 512L);

        // 活跃分享不可删除（须先取消）
        JsonNode active = postJson(owner.token(), "/api/v1/shares", shareBody(1, file.getId(), "DOWNLOAD"));
        long activeId = active.path("data").path("id").asLong();
        trackShare(activeId, active.path("data").path("shareCode").asText());
        JsonNode denied = readJson(mockMvc.perform(delete("/api/v1/shares/" + activeId + "/recycle")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andReturn());
        assertThat(denied.path("code").asInt()).isEqualTo(40005);

        // 取消后删除 -> 回收站
        JsonNode created = postJson(owner.token(), "/api/v1/shares", shareBody(1, file.getId(), "DOWNLOAD"));
        long shareId = created.path("data").path("id").asLong();
        String code = created.path("data").path("shareCode").asText();
        trackShare(shareId, code);
        mockMvc.perform(delete("/api/v1/shares/" + shareId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/shares/" + shareId + "/recycle")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isOk());

        // 已从“我的分享”消失
        JsonNode list = getJson(owner.token(), "/api/v1/shares?page=1&size=50");
        for (JsonNode record : list.path("data").path("records")) {
            assertThat(record.path("id").asLong()).isNotEqualTo(shareId);
        }
        // 回收站可见且类型为 share
        JsonNode recycle = getJson(owner.token(), "/api/v1/recycle?page=1&size=50");
        assertThat(recycle.path("code").asInt()).isZero();
        boolean inRecycle = false;
        for (JsonNode record : recycle.path("data").path("records")) {
            if ("share".equals(record.path("type").asText()) && record.path("id").asLong() == shareId) {
                inRecycle = true;
            }
        }
        assertThat(inRecycle).isTrue();

        // 恢复：重新回到我的分享且保持已取消状态
        Map<String, Object> shareRestore = new HashMap<>();
        shareRestore.put("ids", List.of(shareId));
        shareRestore.put("type", "share");
        JsonNode restored = postJson(owner.token(), "/api/v1/recycle/restore", shareRestore);
        assertThat(restored.path("code").asInt()).isZero();
        assertThat(getJson(owner.token(), "/api/v1/shares/" + shareId).path("data").path("status").asInt()).isZero();

        // 已过期分享同样可删除
        JsonNode expired = postJson(owner.token(), "/api/v1/shares", shareBody(1, file.getId(), "DOWNLOAD"));
        long expiredId = expired.path("data").path("id").asLong();
        trackShare(expiredId, expired.path("data").path("shareCode").asText());
        shareLinkMapper.update(null, Wrappers.<ShareLink>lambdaUpdate()
                .eq(ShareLink::getId, expiredId)
                .set(ShareLink::getExpireTime, LocalDateTime.now().minusDays(1)));
        mockMvc.perform(delete("/api/v1/shares/" + expiredId + "/recycle")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isOk());

        // 再次删除并彻底删除（物理移除分享记录）
        mockMvc.perform(delete("/api/v1/shares/" + shareId + "/recycle")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isOk());
        JsonNode purged = readJson(mockMvc.perform(delete("/api/v1/recycle")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(shareRestore))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())).andReturn());
        assertThat(purged.path("code").asInt()).isZero();
        assertThat(shareLinkMapper.selectById(shareId)).isNull();
    }

    // ------------------------------------------------------------------
    // 辅助方法
    // ------------------------------------------------------------------

    private record UserSession(String username, Long userId, String token) {
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private UserSession newUser() throws Exception {
        String username = "sh" + suffix();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "nickname", "分享测试", "password", PASSWORD))))
                .andExpect(status().isOk());
        SysUser user = sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username));
        assertThat(user).isNotNull();
        userIds.add(user.getId());
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String token = readJson(result).path("data").path("token").asText();
        assertThat(token).isNotBlank();
        return new UserSession(username, user.getId(), token);
    }

    private void trackShare(long shareId, String shareCode) {
        shareIds.add(shareId);
        shareCodes.add(shareCode);
    }

    private Map<String, Object> shareBody(int targetType, long targetId, String permission) {
        Map<String, Object> body = new HashMap<>();
        body.put("targetType", targetType);
        body.put("targetId", targetId);
        body.put("permission", permission);
        return body;
    }

    private long createFolder(String token, long parentId, String name) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("parentId", parentId);
        body.put("name", name);
        JsonNode created = postJson(token, "/api/v1/folders", body);
        assertThat(created.path("code").asInt()).as(created.toString()).isZero();
        return created.path("data").path("id").asLong();
    }

    private FileInfo insertFile(Long userId, long folderId, String name, long size) throws Exception {
        byte[] seed = (name + "-" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(seed));
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(folderId);
        file.setName(name);
        file.setExt("txt");
        file.setSize(size);
        file.setSha256(sha);
        file.setObjectKey(sha.substring(0, 2) + "/" + sha.substring(2, 4) + "/" + sha);
        file.setMimeType("text/plain");
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        return file;
    }

    private String objectKeyOf(byte[] content) throws Exception {
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        return sha.substring(0, 2) + "/" + sha.substring(2, 4) + "/" + sha;
    }

    private JsonNode postJson(String token, String url, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return readJson(mockMvc.perform(builder).andReturn());
    }

    private JsonNode getJson(String token, String url) throws Exception {
        MockHttpServletRequestBuilder builder = get(url);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return readJson(mockMvc.perform(builder).andReturn());
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).as("响应体不应为空").isNotBlank();
        return objectMapper.readTree(body);
    }
}
