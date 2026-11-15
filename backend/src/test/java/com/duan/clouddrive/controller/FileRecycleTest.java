package com.duan.clouddrive.controller;

import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * B3 文件列表/重命名/移动/删除与回收站恢复、彻底删除。
 */
@SpringBootTest
@AutoConfigureMockMvc
class FileRecycleTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FileInfoMapper fileInfoMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private com.duan.clouddrive.mapper.FolderMapper folderMapper;

    private final List<Long> fileIds = new ArrayList<>();

    @BeforeEach
    void purgeStaleArtifacts() {
        SysUser owner = testUser();
        for (com.duan.clouddrive.entity.Folder folder : folderMapper.selectAllDeleted(owner.getId())) {
            folderMapper.physicalDelete(folder.getId(), owner.getId());
        }
        for (FileInfo file : fileInfoMapper.selectAllDeleted(owner.getId())) {
            fileInfoMapper.physicalDelete(file.getId(), owner.getId());
        }
    }

    @AfterEach
    void cleanup() {
        SysUser owner = sysUserMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, "test"));
        for (Long id : fileIds) {
            fileInfoMapper.physicalDelete(id, owner.getId());
        }
        fileIds.clear();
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

    private SysUser testUser() {
        return sysUserMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, "test"));
    }

    private FileInfo insertFile(String name) {
        SysUser user = testUser();
        FileInfo file = new FileInfo();
        file.setUserId(user.getId());
        file.setFolderId(0L);
        file.setName(name);
        file.setExt("txt");
        file.setSize(128L);
        file.setSha256("0".repeat(64));
        file.setObjectKey("test/" + name);
        file.setMimeType("text/plain");
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        fileIds.add(file.getId());
        return file;
    }

    @Test
    @DisplayName("文件列表 → 重命名 → 删除 → 回收站恢复 → 彻底删除")
    void fileLifecycle() throws Exception {
        String token = login();
        String name = "测试文件" + System.currentTimeMillis() + ".txt";
        FileInfo file = insertFile(name);

        mockMvc.perform(get("/api/v1/files").param("folderId", "0").param("keyword", name)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value(name));

        String renamed = "改名" + System.currentTimeMillis() + ".md";
        mockMvc.perform(put("/api/v1/files/" + file.getId() + "/rename")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", renamed))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value(renamed));

        mockMvc.perform(delete("/api/v1/files/" + file.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/recycle").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(post("/api/v1/recycle/restore")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(file.getId()), "type", "file"))))
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/files/" + file.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value(renamed));

        mockMvc.perform(delete("/api/v1/files/" + file.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(delete("/api/v1/recycle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(file.getId()), "type", "file"))))
                .andExpect(jsonPath("$.code").value(0));

        assertThat(fileInfoMapper.selectAnyById(file.getId(), testUser().getId())).isNull();
    }

    @Test
    @DisplayName("时间字段序列化为 yyyy-MM-dd HH:mm:ss")
    void listTimeFormat() throws Exception {
        String token = login();
        String name = "时间格式" + System.currentTimeMillis() + ".txt";
        insertFile(name);
        mockMvc.perform(get("/api/v1/files").param("folderId", "0").param("keyword", name)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].createTime",
                        matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")));
    }

    @Test
    @DisplayName("回收站分页参数越界：clamp 后正常返回")
    void recyclePagingClamped() throws Exception {
        String token = login();
        mockMvc.perform(get("/api/v1/recycle").param("page", "0").param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10));
    }

    @Test
    @DisplayName("彻底删除仅接受回收站记录：活跃文件返回 30001")
    void purgeActiveFileRejected() throws Exception {
        String token = login();
        FileInfo file = insertFile("活跃文件" + System.currentTimeMillis() + ".txt");
        mockMvc.perform(delete("/api/v1/recycle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(file.getId()), "type", "file"))))
                .andExpect(jsonPath("$.code").value(30001));
        assertThat(fileInfoMapper.selectAnyById(file.getId(), testUser().getId())).isNotNull();
    }

    @Test
    @DisplayName("访问不属于自己的文件：30001")
    void fileNotFound() throws Exception {
        String token = login();
        mockMvc.perform(get("/api/v1/files/999999999").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(30001));
    }
}