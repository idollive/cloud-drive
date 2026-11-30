package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.OperationLogMapper;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C4 版本管理全链路：版本列表懒初始化、覆盖上传生成新版本、历史版本下载、回滚生成新版本、
 * 删除版本（当前版本 30012 / 不存在 30011）、跨用户 30001，以及 TD4 回收站 SQL 分页。
 * 每个用例使用随机注册的独立用户，避免共享 seed 用户的数据干扰。
 */
@SpringBootTest
@AutoConfigureMockMvc
class VersionFlowTest {

    private static final String PASSWORD = "abc123456";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final int CHUNK = 262144;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FileInfoMapper fileInfoMapper;
    @Autowired
    private FileVersionMapper fileVersionMapper;
    @Autowired
    private FolderMapper folderMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private OperationLogMapper operationLogMapper;
    @Autowired
    private StorageService storageService;

    private final List<String> createdUsernames = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();
    private final List<Long> folderIds = new ArrayList<>();
    private final List<String> objectKeys = new ArrayList<>();

    private String username;
    private String token;

    @AfterEach
    void cleanup() {
        SysUser owner = byUsername(username);
        Long userId = owner == null ? null : owner.getId();
        if (userId != null) {
            for (Long id : fileIds) {
                fileVersionMapper.delete(Wrappers.<FileVersion>lambdaQuery().eq(FileVersion::getFileId, id));
                FileInfo file = fileInfoMapper.selectAnyById(id, userId);
                if (file != null) {
                    fileInfoMapper.physicalDelete(id, userId);
                }
            }
            for (Long id : folderIds) {
                folderMapper.physicalDelete(id, userId);
            }
            for (String key : objectKeys) {
                if (fileInfoMapper.countAnyByObjectKey(key) == 0) {
                    try {
                        storageService.delete(key);
                    } catch (RuntimeException ignored) {
                        // 清理对象失败不影响测试结果
                    }
                }
            }
            operationLogMapper.delete(Wrappers.<OperationLog>lambdaQuery().eq(OperationLog::getUserId, userId));
        }
        for (String name : createdUsernames) {
            sysUserMapper.delete(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, name));
            SysUser left = byUsername(name);
            if (left != null) {
                sysUserMapper.deleteById(left.getId());
            }
        }
        createdUsernames.clear();
        fileIds.clear();
        folderIds.clear();
        objectKeys.clear();
    }

    private SysUser byUsername(String name) {
        return name == null ? null : sysUserMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, name));
    }

    /** 注册一个随机用户并登录，返回 Token（同时复用为主用户）。 */
    private String newUserToken() throws Exception {
        String name = "vb" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        createdUsernames.add(name);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", name, "nickname", "版本测试", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", name, "password", PASSWORD))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String loginToken = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
        if (username == null) {
            username = name;
            token = loginToken;
        }
        return loginToken;
    }

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static byte[] randomBytes(int size, int seed) {
        byte[] data = new byte[size];
        new Random(seed).nextBytes(data);
        return data;
    }

    private static String objectKeyOf(String sha) {
        return sha.substring(0, 2) + "/" + sha.substring(2, 4) + "/" + sha;
    }

    /** 下载预签名 URL 内容；SeaweedFS 对刚写入的对象偶发 404，短暂重试（预签名有效期 300s）。 */
    private static byte[] fetch(String url) throws Exception {
        HttpResponse<byte[]> response = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(url)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                return response.body();
            }
            Thread.sleep(300);
        }
        assertThat(response).isNotNull();
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    /** 单分片上传并合并；fileId 非空表示覆盖上传到已有文件。返回文件 ID。 */
    private long uploadAndMerge(byte[] content, String sha, String fileName, Long fileId) throws Exception {
        Map<String, Object> initBody = new HashMap<>();
        initBody.put("fileName", fileName);
        initBody.put("fileSize", content.length);
        initBody.put("sha256", sha);
        initBody.put("chunkSize", CHUNK);
        if (fileId != null) {
            initBody.put("fileId", fileId);
        }
        MvcResult init = mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(initBody)))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalChunks").value(1))
                .andReturn();
        String uploadId = objectMapper.readTree(init.getResponse().getContentAsString())
                .path("data").path("uploadId").asText();

        MockMultipartFile chunk = new MockMultipartFile("chunk", "chunk0",
                MediaType.APPLICATION_OCTET_STREAM_VALUE, content);
        mockMvc.perform(multipart("/api/v1/files/upload/chunk")
                        .file(chunk)
                        .param("uploadId", uploadId)
                        .param("chunkIndex", "0")
                        .param("chunkSha256", sha)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));

        Map<String, Object> mergeBody = new HashMap<>();
        mergeBody.put("uploadId", uploadId);
        if (fileId != null) {
            mergeBody.put("fileId", fileId);
        }
        MvcResult merged = mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mergeBody)))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long id = objectMapper.readTree(merged.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        if (fileId == null) {
            fileIds.add(id);
        }
        String key = objectKeyOf(sha);
        if (!objectKeys.contains(key)) {
            objectKeys.add(key);
        }
        return id;
    }

    private long createFolder(String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/folders")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", 0, "name", name))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        folderIds.add(id);
        return id;
    }

    @Test
    @DisplayName("版本列表 → 覆盖上传 → 历史下载 → 回滚 → 删除版本 → 回收站分页")
    void versionLifecycle() throws Exception {
        newUserToken();
        byte[] v1 = randomBytes(1024, 7);
        String sha1 = sha256(v1);
        // 扩展名需落在 E6 上传白名单内（.bin 会被 UploadPolicy 拒绝），版本逻辑与扩展名无关
        String fileName = "version-" + System.currentTimeMillis() + ".zip";
        long fileId = uploadAndMerge(v1, sha1, fileName, null);

        // 1. 首次访问版本列表：懒初始化出 v1，且标记为当前版本
        mockMvc.perform(get("/api/v1/files/" + fileId + "/versions").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].versionNo").value(1))
                .andExpect(jsonPath("$.data[0].size").value(v1.length))
                .andExpect(jsonPath("$.data[0].sha256").value(sha1))
                .andExpect(jsonPath("$.data[0].remark").value("初始版本"))
                .andExpect(jsonPath("$.data[0].isCurrent").value(true))
                .andExpect(jsonPath("$.data[0].createTime").isNotEmpty());

        // 2. 覆盖上传：保留文件 ID 与名称，内容更新为 v2
        byte[] v2 = randomBytes(2048, 11);
        String sha2 = sha256(v2);
        long overwrittenId = uploadAndMerge(v2, sha2, "overwrite.zip", fileId);
        assertThat(overwrittenId).isEqualTo(fileId);
        mockMvc.perform(get("/api/v1/files/" + fileId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value(fileName))
                .andExpect(jsonPath("$.data.size").value(v2.length))
                .andExpect(jsonPath("$.data.sha256").value(sha2))
                .andExpect(jsonPath("$.data.versionCount").value(2));

        // 3. v2 为当前版本，v1 仍可下载旧内容（302 到签名 URL）
        mockMvc.perform(get("/api/v1/files/" + fileId + "/versions").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].versionNo").value(2))
                .andExpect(jsonPath("$.data[0].isCurrent").value(true))
                .andExpect(jsonPath("$.data[0].remark").value("覆盖上传"))
                .andExpect(jsonPath("$.data[0].sha256").value(sha2))
                .andExpect(jsonPath("$.data[1].versionNo").value(1))
                .andExpect(jsonPath("$.data[1].isCurrent").value(false));
        MvcResult oldVersionDownload = mockMvc.perform(get("/api/v1/files/" + fileId + "/versions/1/download")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isFound())
                .andReturn();
        assertThat(sha256(fetch(oldVersionDownload.getResponse().getHeader("Location")))).isEqualTo(sha1);

        // 4. 回滚到 v1：生成 v3，当前内容恢复为 v1
        mockMvc.perform(post("/api/v1/files/" + fileId + "/versions/1/rollback").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(fileId))
                .andExpect(jsonPath("$.data.size").value(v1.length))
                .andExpect(jsonPath("$.data.sha256").value(sha1));
        // 回滚响应只带文件基本信息，versionCount 需查详情接口
        mockMvc.perform(get("/api/v1/files/" + fileId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.size").value(v1.length))
                .andExpect(jsonPath("$.data.sha256").value(sha1))
                .andExpect(jsonPath("$.data.versionCount").value(3));
        mockMvc.perform(get("/api/v1/files/" + fileId + "/versions").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].versionNo").value(3))
                .andExpect(jsonPath("$.data[0].remark").value("回滚到 v1"))
                .andExpect(jsonPath("$.data[0].isCurrent").value(true));
        MvcResult currentDownload = mockMvc.perform(get("/api/v1/files/" + fileId + "/download")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isFound())
                .andReturn();
        assertThat(sha256(fetch(currentDownload.getResponse().getHeader("Location")))).isEqualTo(sha1);

        // 5. 跨用户访问版本接口：30001
        String otherToken = newUserToken();
        mockMvc.perform(get("/api/v1/files/" + fileId + "/versions").header(AUTH, "Bearer " + otherToken))
                .andExpect(jsonPath("$.code").value(30001));
        mockMvc.perform(post("/api/v1/files/" + fileId + "/versions/1/rollback").header(AUTH, "Bearer " + otherToken))
                .andExpect(jsonPath("$.code").value(30001));

        // 6. 删除旧版本成功；删除当前版本 30012；删除不存在的版本 30011
        mockMvc.perform(delete("/api/v1/files/" + fileId + "/versions/1").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(delete("/api/v1/files/" + fileId + "/versions/3").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(30012));
        mockMvc.perform(delete("/api/v1/files/" + fileId + "/versions/99").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(30011));
        mockMvc.perform(get("/api/v1/files/" + fileId + "/versions").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.length()").value(2));

        // 7. TD4：回收站 UNION ALL 分页（文件 + 文件夹各一条）
        long folderId = createFolder("recycle-" + System.currentTimeMillis());
        mockMvc.perform(delete("/api/v1/folders/" + folderId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(delete("/api/v1/files/" + fileId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        MvcResult recycle = mockMvc.perform(get("/api/v1/recycle").param("page", "1").param("size", "10")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andReturn();
        JsonNode records = objectMapper.readTree(recycle.getResponse().getContentAsString())
                .path("data").path("records");
        Map<String, JsonNode> byType = new HashMap<>();
        records.forEach(node -> byType.put(node.path("type").asText(), node));
        assertThat(byType).containsKeys("file", "folder");
        assertThat(byType.get("file").path("id").asLong()).isEqualTo(fileId);
        assertThat(byType.get("file").path("size").asLong()).isEqualTo(v1.length);
        assertThat(byType.get("file").path("name").asText()).isEqualTo(fileName);
        assertThat(byType.get("folder").path("id").asLong()).isEqualTo(folderId);
        // 文件夹在回收站没有大小：Jackson 省略 null 字段，序列化后该字段缺失
        assertThat(byType.get("folder").path("size").isMissingNode()
                || byType.get("folder").path("size").isNull()).isTrue();
        // 按删除时间倒序（字符串格式 yyyy-MM-dd HH:mm:ss，可直接比较）
        assertThat(records.get(0).path("deletedTime").asText())
                .isGreaterThanOrEqualTo(records.get(1).path("deletedTime").asText());

        // 深分页返回空记录但 total 不变
        mockMvc.perform(get("/api/v1/recycle").param("page", "3").param("size", "1")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records.length()").value(0));

        // 回收站分页 clamp 仍生效（page=0/size=0 → 1/10）
        mockMvc.perform(get("/api/v1/recycle").param("page", "0").param("size", "0")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10));
    }
}
