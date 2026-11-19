package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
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

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * FR-02-08 / docs/03 POST /files/{id}/copy：复制文件复用对象实体、副本命名去重、
 * 目标目录不存在 30004、他人文件 30001。
 */
@SpringBootTest
@AutoConfigureMockMvc
class FileCopyTest {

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
    private SysUserMapper sysUserMapper;
    @Autowired
    private OperationLogMapper operationLogMapper;
    @Autowired
    private StorageService storageService;

    private final List<String> createdUsernames = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();
    private final List<String> objectKeys = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    private String token;

    @AfterEach
    void cleanup() {
        for (Long userId : userIds) {
            for (Long id : fileIds) {
                fileVersionMapper.delete(Wrappers.<FileVersion>lambdaQuery().eq(FileVersion::getFileId, id));
                if (fileInfoMapper.selectAnyById(id, userId) != null) {
                    fileInfoMapper.physicalDelete(id, userId);
                }
            }
            for (String key : objectKeys) {
                if (fileInfoMapper.countAnyByObjectKey(key) == 0) {
                    try {
                        storageService.delete(key);
                    } catch (RuntimeException ignored) {
                        // 清理失败不影响测试结论
                    }
                }
            }
            operationLogMapper.delete(Wrappers.<OperationLog>lambdaQuery().eq(OperationLog::getUserId, userId));
        }
        for (String name : createdUsernames) {
            SysUser left = sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, name));
            if (left != null) {
                sysUserMapper.deleteById(left.getId());
            }
        }
        createdUsernames.clear();
        fileIds.clear();
        objectKeys.clear();
        userIds.clear();
    }

    private String newUserToken() throws Exception {
        String name = "cp" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        createdUsernames.add(name);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", name, "nickname", "复制测试", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", name, "password", PASSWORD))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        SysUser user = sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, name));
        userIds.add(user.getId());
        return objectMapper.readTree(login.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    private JsonNode upload(String userToken, String fileName, byte[] data) throws Exception {
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        MvcResult init = mockMvc.perform(post("/api/v1/files/upload/init")
                        .header(AUTH, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", fileName, "fileSize", data.length, "sha256", sha, "chunkSize", CHUNK))))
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
                        .header(AUTH, "Bearer " + userToken))
                .andExpect(jsonPath("$.code").value(0));
        MvcResult merged = mockMvc.perform(post("/api/v1/files/upload/merge")
                        .header(AUTH, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("uploadId", uploadId))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode dataNode = objectMapper.readTree(merged.getResponse().getContentAsString()).path("data");
        fileIds.add(dataNode.path("id").asLong());
        objectKeys.add(dataNode.path("objectKey").asText());
        return dataNode;
    }

    private JsonNode copy(String userToken, long fileId, long folderId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/files/" + fileId + "/copy")
                        .header(AUTH, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", folderId))))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        if (node.path("code").asInt() == 0) {
            fileIds.add(node.path("data").path("id").asLong());
        }
        return node;
    }

    @Test
    @DisplayName("复制文件 → 同名副本自动编号 → 复用对象实体与版本快照")
    void copyCreatesNumberedDuplicate() throws Exception {
        String userToken = newUserToken();
        byte[] data = new byte[2048];
        new Random(7).nextBytes(data);
        JsonNode source = upload(userToken, "报告.txt", data);

        JsonNode first = copy(userToken, source.path("id").asLong(), 0L);
        assertThat(first.path("code").asInt()).isZero();
        assertThat(first.path("data").path("name").asText()).isEqualTo("报告 - 副本.txt");
        assertThat(first.path("data").path("sha256").asText()).isEqualTo(source.path("sha256").asText());
        assertThat(first.path("data").path("size").asLong()).isEqualTo(source.path("size").asLong());

        JsonNode second = copy(userToken, source.path("id").asLong(), 0L);
        assertThat(second.path("data").path("name").asText()).isEqualTo("报告 - 副本(2).txt");

        long copyId = first.path("data").path("id").asLong();
        FileInfo copied = fileInfoMapper.selectById(copyId);
        FileInfo origin = fileInfoMapper.selectById(source.path("id").asLong());
        assertThat(copied.getObjectKey()).isEqualTo(origin.getObjectKey());
        assertThat(copied.getSha256()).isEqualTo(origin.getSha256());
        assertThat(copied.getSize()).isEqualTo(origin.getSize());
        List<FileVersion> versions = fileVersionMapper.selectList(
                Wrappers.<FileVersion>lambdaQuery().eq(FileVersion::getFileId, copyId));
        assertThat(versions).hasSize(1);
        assertThat(versions.get(0).getVersionNo()).isEqualTo(1);
        assertThat(versions.get(0).getRemark()).contains("复制自文件");
        assertThat(versions.get(0).getObjectKey()).isEqualTo(origin.getObjectKey());

        // 副本按完整大小占用配额：上传 1 份 + 复制 2 份
        SysUser owner = sysUserMapper.selectById(userIds.get(userIds.size() - 1));
        assertThat(owner.getUsedBytes()).isEqualTo(3L * data.length);
    }

    @Test
    @DisplayName("body 用文档字段 folderId 也可复制（与 parentId 兼容）")
    void copyAcceptsDocumentedFolderIdField() throws Exception {
        String userToken = newUserToken();
        JsonNode source = upload(userToken, "兼容.txt", new byte[]{9, 8, 7});
        MvcResult result = mockMvc.perform(post("/api/v1/files/" + source.path("id").asLong() + "/copy")
                        .header(AUTH, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("folderId", 0L))))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(node.path("code").asInt()).isZero();
        fileIds.add(node.path("data").path("id").asLong());
        assertThat(node.path("data").path("name").asText()).isEqualTo("兼容 - 副本.txt");
    }

    @Test
    @DisplayName("复制到不存在的目录 30004；他人文件 30001")
    void copyRejectsIllegalTargets() throws Exception {
        String ownerToken = newUserToken();
        JsonNode source = upload(ownerToken, "机密.txt", new byte[]{1, 2, 3, 4});

        assertThat(copy(ownerToken, source.path("id").asLong(), 987654321L).path("code").asInt())
                .isEqualTo(30004);

        String otherToken = newUserToken();
        assertThat(copy(otherToken, source.path("id").asLong(), 0L).path("code").asInt())
                .isEqualTo(30001);
    }
}
