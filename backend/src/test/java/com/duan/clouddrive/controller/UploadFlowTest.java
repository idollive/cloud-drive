package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.entity.UploadTask;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.UploadTaskMapper;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B4 分片上传/断点续传、B5 秒传、B6 下载签名 URL。
 */
@SpringBootTest
@AutoConfigureMockMvc
class UploadFlowTest {

    private static final int CHUNK = 262144;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FileInfoMapper fileInfoMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private UploadTaskMapper uploadTaskMapper;
    @Autowired
    private StorageService storageService;

    private final List<Long> fileIds = new ArrayList<>();
    private final List<String> uploadIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SysUser owner = testUser();
        for (Long id : fileIds) {
            FileInfo file = fileInfoMapper.selectAnyById(id, owner.getId());
            if (file == null) {
                continue;
            }
            fileInfoMapper.physicalDelete(id, owner.getId());
            if (file.getSize() != null) {
                sysUserMapper.decreaseUsedBytes(owner.getId(), file.getSize());
            }
            if (file.getObjectKey() != null && fileInfoMapper.countAnyByObjectKey(file.getObjectKey()) == 0) {
                storageService.delete(file.getObjectKey());
            }
        }
        fileIds.clear();
        for (String uploadId : uploadIds) {
            uploadTaskMapper.delete(Wrappers.<UploadTask>lambdaQuery().eq(UploadTask::getUploadId, uploadId));
        }
        uploadIds.clear();
    }

    private SysUser testUser() {
        return sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, "test"));
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "test", "password", "test123456"))))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(node.path("code").asInt()).isZero();
        return node.path("data").path("token").asText();
    }

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        new Random(42).nextBytes(data);
        return data;
    }

    private void uploadChunk(String token, String uploadId, int index, byte[] data) throws Exception {
        MockMultipartFile chunk = new MockMultipartFile("chunk", "chunk" + index,
                MediaType.APPLICATION_OCTET_STREAM_VALUE, data);
        mockMvc.perform(multipart("/api/v1/files/upload/chunk")
                        .file(chunk)
                        .param("uploadId", uploadId)
                        .param("chunkIndex", String.valueOf(index))
                        .param("chunkSha256", sha256(data))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("分片上传 → 断点查询 → 合并 → 下载校验 SHA-256")
    void chunkedUploadAndDownload() throws Exception {
        String token = login();
        byte[] content = randomBytes(600000);
        String sha = sha256(content);

        MvcResult init = mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", "big-" + System.currentTimeMillis() + ".zip",
                                "fileSize", content.length,
                                "sha256", sha,
                                "chunkSize", CHUNK))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalChunks").value(3))
                .andExpect(jsonPath("$.data.chunkSize").value(CHUNK))
                .andReturn();
        JsonNode initData = objectMapper.readTree(init.getResponse().getContentAsString()).path("data");
        String uploadId = initData.path("uploadId").asText();
        uploadIds.add(uploadId);

        mockMvc.perform(get("/api/v1/files/upload/" + uploadId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.uploadedChunks.length()").value(0));

        mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("uploadId", uploadId))))
                .andExpect(jsonPath("$.code").value(30009));

        byte[] part0 = java.util.Arrays.copyOfRange(content, 0, CHUNK);
        byte[] part1 = java.util.Arrays.copyOfRange(content, CHUNK, CHUNK * 2);
        byte[] part2 = java.util.Arrays.copyOfRange(content, CHUNK * 2, content.length);
        uploadChunk(token, uploadId, 0, part0);
        mockMvc.perform(get("/api/v1/files/upload/" + uploadId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.uploadedChunks[0]").value(0));
        uploadChunk(token, uploadId, 2, part2);
        uploadChunk(token, uploadId, 1, part1);

        MvcResult merged = mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("uploadId", uploadId))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.size").value(content.length))
                .andExpect(jsonPath("$.data.sha256").value(sha))
                .andExpect(jsonPath("$.data.createTime",
                        matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
                .andReturn();
        long fileId = objectMapper.readTree(merged.getResponse().getContentAsString()).path("data").path("id").asLong();
        fileIds.add(fileId);

        MvcResult download = mockMvc.perform(get("/api/v1/files/" + fileId + "/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isFound())
                .andReturn();
        String location = download.getResponse().getHeader("Location");
        assertThat(location).isNotBlank();
        mockMvc.perform(get("/api/v1/files/" + fileId + "/download/url")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.url", containsString("response-content-disposition")))
                .andExpect(jsonPath("$.data.expireSeconds").value(300));

        HttpResponse<byte[]> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(location)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(sha256(response.body())).isEqualTo(sha);
    }

    @Test
    @DisplayName("秒传：相同 SHA-256 命中并创建文件记录")
    void fastUploadHit() throws Exception {
        String token = login();
        SysUser owner = testUser();
        String sha = sha256(("seed-" + System.nanoTime()).getBytes());
        FileInfo seed = new FileInfo();
        seed.setUserId(owner.getId());
        seed.setFolderId(0L);
        seed.setName("seed-" + System.nanoTime() + ".txt");
        seed.setExt("txt");
        seed.setSize(123L);
        seed.setSha256(sha);
        seed.setObjectKey("aa/bb/" + sha);
        seed.setMimeType("text/plain");
        seed.setCurrentVersion(1);
        seed.setCreateTime(LocalDateTime.now());
        seed.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(seed);
        fileIds.add(seed.getId());

        MvcResult check = mockMvc.perform(post("/api/v1/files/upload/check")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "copy-" + System.nanoTime() + ".txt",
                                "size", 123,
                                "sha256", sha))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hit").value(true))
                .andReturn();
        long copyId = objectMapper.readTree(check.getResponse().getContentAsString()).path("data").path("fileId").asLong();
        fileIds.add(copyId);
        assertThat(copyId).isNotEqualTo(seed.getId());
    }

    @Test
    @DisplayName("单文件超限：30003")
    void fileTooLarge() throws Exception {
        String token = login();
        mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", "huge.zip",
                                "fileSize", 3147483648L,
                                "sha256", "a".repeat(64)))))
                .andExpect(jsonPath("$.code").value(30003));
    }

    @Test
    @DisplayName("配额不足：30002")
    void quotaExceeded() throws Exception {
        String token = login();
        SysUser user = testUser();
        long origin = user.getQuotaBytes();
        try {
            user.setQuotaBytes(user.getUsedBytes() + 10);
            sysUserMapper.updateById(user);
            mockMvc.perform(post("/api/v1/files/upload/init")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "fileName", "over.zip",
                                    "fileSize", 1024,
                                    "sha256", "b".repeat(64)))))
                    .andExpect(jsonPath("$.code").value(30002));
        } finally {
            user.setQuotaBytes(origin);
            sysUserMapper.updateById(user);
        }
    }

    @Test
    @DisplayName("上传类型白名单：分片初始化拒绝 .sh 与 .exe")
    void rejectsExecutableExtensions() throws Exception {
        String token = login();
        for (String name : List.of("evil.sh", "evil.exe")) {
            mockMvc.perform(post("/api/v1/files/upload/init")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "fileName", name,
                                    "fileSize", 1024,
                                    "sha256", "c".repeat(64)))))
                    .andExpect(jsonPath("$.code").value(10001));
        }
    }

    @Test
    @DisplayName("在线创建 md 文件：写入内容、生成初始版本、内容可回读")
    void createTextFile() throws Exception {
        String token = login();
        String content = "# 标题\n\n在线创建的 Markdown 内容。";
        String name = "created-" + System.currentTimeMillis() + ".md";
        MvcResult created = mockMvc.perform(post("/api/v1/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "folderId", 0,
                                "content", content))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.size").value(content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length))
                .andExpect(jsonPath("$.data.sha256").value(sha256(content.getBytes(java.nio.charset.StandardCharsets.UTF_8))))
                .andExpect(jsonPath("$.data.currentVersion").value(1))
                .andReturn();
        long fileId = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        fileIds.add(fileId);

        MvcResult body = mockMvc.perform(get("/api/v1/files/" + fileId + "/preview/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(body.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo(content);
    }

    @Test
    @DisplayName("在线创建类型限制：拒绝 .exe 与白名单内不可编辑的 .docx")
    void createFileRejectsUnsupportedTypes() throws Exception {
        String token = login();
        for (String name : List.of("evil.exe", "doc.docx")) {
            mockMvc.perform(post("/api/v1/files")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", name,
                                    "folderId", 0,
                                    "content", "x"))))
                    .andExpect(jsonPath("$.code").value(10001));
        }
    }

    @Test
    @DisplayName("在线创建同名冲突：30006")
    void createFileNameConflict() throws Exception {
        String token = login();
        String name = "conflict-" + System.currentTimeMillis() + ".txt";
        MvcResult first = mockMvc.perform(post("/api/v1/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "folderId", 0,
                                "content", ""))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        fileIds.add(objectMapper.readTree(first.getResponse().getContentAsString()).path("data").path("id").asLong());

        mockMvc.perform(post("/api/v1/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "folderId", 0,
                                "content", ""))))
                .andExpect(jsonPath("$.code").value(30006));
    }

    @Test
    @DisplayName("在线编辑保存：txt/csv 可保存并生成新版本，docx 拒绝")
    void saveContentForTextFiles() throws Exception {
        String token = login();
        // txt：创建 → 打开编辑会话 → 保存内容 → 回读校验
        MvcResult txtCreated = mockMvc.perform(post("/api/v1/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "edit-" + System.currentTimeMillis() + ".txt",
                                "folderId", 0,
                                "content", "line1"))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long txtId = objectMapper.readTree(txtCreated.getResponse().getContentAsString()).path("data").path("id").asLong();
        fileIds.add(txtId);

        mockMvc.perform(post("/api/v1/files/" + txtId + "/edit/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.baseVersion").value(1));

        String updated = "line1\nline2 updated";
        mockMvc.perform(put("/api/v1/files/" + txtId + "/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "content", updated,
                                "baseVersion", 1,
                                "remark", "在线编辑保存"))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.currentVersion").value(2))
                .andExpect(jsonPath("$.data.size").value(updated.getBytes(java.nio.charset.StandardCharsets.UTF_8).length));

        MvcResult txtBody = mockMvc.perform(get("/api/v1/files/" + txtId + "/preview/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn();
        assertThat(txtBody.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).isEqualTo(updated);

        // csv：编辑会话可打开
        MvcResult csvCreated = mockMvc.perform(post("/api/v1/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "edit-" + System.currentTimeMillis() + ".csv",
                                "folderId", 0,
                                "content", "a,b"))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long csvId = objectMapper.readTree(csvCreated.getResponse().getContentAsString()).path("data").path("id").asLong();
        fileIds.add(csvId);
        mockMvc.perform(post("/api/v1/files/" + csvId + "/edit/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));

        // docx：上传真实文件后，在线保存应被类型拒绝（10001）
        byte[] docBytes = randomBytes(1024);
        MvcResult docCreated = mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", "edit.docx",
                                "fileSize", docBytes.length,
                                "sha256", sha256(docBytes)))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String uploadId = objectMapper.readTree(docCreated.getResponse().getContentAsString()).path("data").path("uploadId").asText();
        uploadIds.add(uploadId);
        uploadChunk(token, uploadId, 0, docBytes);
        MvcResult docMerged = mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("uploadId", uploadId))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long docId = objectMapper.readTree(docMerged.getResponse().getContentAsString()).path("data").path("id").asLong();
        fileIds.add(docId);

        mockMvc.perform(put("/api/v1/files/" + docId + "/content")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "x"))))
                .andExpect(jsonPath("$.code").value(10001));
    }
}
