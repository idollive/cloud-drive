package com.duan.clouddrive.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 阶段 H：文件夹打包下载、分享文件夹打包、批量移动/下载/删除与在线预览。
 */
@SpringBootTest
@AutoConfigureMockMvc
class BundleFlowTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final int CHUNK = 262144;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("H1/H2/H3：文件夹 ZIP、分享 ZIP、批量操作与预览")
    void bundleAndBatchLifecycle() throws Exception {
        String token = newUserToken();
        long folderA = createFolder(token, 0L, "打包A");
        long folderB = createFolder(token, folderA, "子目录B");
        long file1 = upload(token, folderA, "a.txt", randomBytes(512, 1));
        long file2 = upload(token, folderB, "b.txt", randomBytes(768, 2));

        // H3：在线预览
        mockMvc.perform(get("/api/v1/files/" + file1 + "/preview/url").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.url").isNotEmpty())
                .andExpect(jsonPath("$.data.previewable").value(true));

        // H1：所有者文件夹打包（保留子目录）
        MvcResult folderZip = mockMvc.perform(get("/api/v1/folders/" + folderA + "/download/zip")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("application/zip")))
                .andReturn();
        assertThat(zipEntries(folderZip.getResponse().getContentAsByteArray()))
                .contains("打包A/a.txt", "打包A/子目录B/b.txt");

        // H1：公开文件夹分享打包
        MvcResult share = mockMvc.perform(post("/api/v1/shares")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetType", 2, "targetId", folderA, "permission", "DOWNLOAD"))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String code = objectMapper.readTree(share.getResponse().getContentAsString())
                .path("data").path("shareCode").asText();
        MvcResult shareZip = mockMvc.perform(get("/api/v1/s/" + code + "/download/zip"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(zipEntries(shareZip.getResponse().getContentAsByteArray()))
                .contains("打包A/a.txt", "打包A/子目录B/b.txt");

        // H2：批量移动到根目录
        mockMvc.perform(put("/api/v1/files/batch/move")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fileIds", List.of(file1, file2), "folderId", 0))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(2));
        mockMvc.perform(get("/api/v1/files?folderId=0&page=1&size=10").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(2));

        // H2：批量下载 ZIP
        MvcResult batchZip = mockMvc.perform(post("/api/v1/files/batch/download")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fileIds", List.of(file1, file2)))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString("application/zip")))
                .andReturn();
        assertThat(zipEntries(batchZip.getResponse().getContentAsByteArray()))
                .contains("a.txt", "b.txt");

        // H2：批量删除入回收站
        mockMvc.perform(post("/api/v1/files/batch/delete")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fileIds", List.of(file1, file2)))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(2));
        mockMvc.perform(get("/api/v1/files?folderId=0&page=1&size=10").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/v1/recycle?page=1&size=10").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));
    }

    private String newUserToken() throws Exception {
        String username = "bundle" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "nickname", "打包测试", "password", "abc123456"))))
                .andExpect(jsonPath("$.code").value(0));
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", "abc123456"))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(login.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    private long createFolder(String token, long parentId, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/folders")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", parentId, "name", name))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long upload(String token, long folderId, String fileName, byte[] data) throws Exception {
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        MvcResult init = mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", fileName, "fileSize", data.length, "sha256", sha,
                                "chunkSize", CHUNK, "folderId", folderId))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String uploadId = objectMapper.readTree(init.getResponse().getContentAsString())
                .path("data").path("uploadId").asText();
        mockMvc.perform(multipart("/api/v1/files/upload/chunk")
                        .file(new MockMultipartFile("chunk", "chunk0",
                                MediaType.APPLICATION_OCTET_STREAM_VALUE, data))
                        .param("uploadId", uploadId)
                        .param("chunkIndex", "0")
                        .param("chunkSha256", sha)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        MvcResult merged = mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("uploadId", uploadId))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode mergedData = objectMapper.readTree(merged.getResponse().getContentAsString()).path("data");
        return mergedData.path("id").asLong();
    }

    private static List<String> zipEntries(byte[] bytes) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
                zip.closeEntry();
            }
        }
        return names;
    }

    private static byte[] randomBytes(int size, int seed) {
        byte[] data = new byte[size];
        new Random(seed).nextBytes(data);
        return data;
    }
}