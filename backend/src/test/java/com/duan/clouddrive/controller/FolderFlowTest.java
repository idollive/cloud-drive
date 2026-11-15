package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FolderMapper;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * B2 文件夹：新建多级、树、面包屑、重命名、移动、递归删除。
 * 使用 seed 用户 test/test123456。
 */
@SpringBootTest
@AutoConfigureMockMvc
class FolderFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FolderMapper folderMapper;
    @Autowired
    private SysUserMapper sysUserMapper;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SysUser owner = sysUserMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, "test"));
        for (Long id : created) {
            folderMapper.physicalDelete(id, owner.getId());
        }
        created.clear();
    }

    private String login() throws Exception {
        return login("test", "test123456");
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(node.path("code").asInt()).isZero();
        return node.path("data").path("token").asText();
    }

    private long createFolder(String token, long parentId, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/folders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", parentId, "name", name))))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        created.add(id);
        return id;
    }

    @Test
    @DisplayName("多级目录、树、面包屑、重命名、移动、递归删除")
    void folderLifecycle() throws Exception {
        String token = login();
        String nameA = "文档" + System.currentTimeMillis();
        long a = createFolder(token, 0, nameA);
        long b = createFolder(token, a, "子目录");

        mockMvc.perform(get("/api/v1/folders/tree").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/folders/" + b + "/breadcrumb").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(0))
                .andExpect(jsonPath("$.data[1].name").value(nameA))
                .andExpect(jsonPath("$.data[2].name").value("子目录"));

        mockMvc.perform(put("/api/v1/folders/" + a + "/rename")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", nameA + "改"))))
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(put("/api/v1/folders/" + b + "/move")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", 0))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.parentId").value(0));

        mockMvc.perform(delete("/api/v1/folders/" + a).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        Folder deleted = folderMapper.selectById(a);
        assertThat(deleted).isNull();
    }

    @Test
    @DisplayName("移动到自身子目录：30007")
    void moveIntoDescendantFails() throws Exception {
        String token = login();
        long a = createFolder(token, 0, "父" + System.currentTimeMillis());
        long b = createFolder(token, a, "子");
        mockMvc.perform(put("/api/v1/folders/" + a + "/move")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", b))))
                .andExpect(jsonPath("$.code").value(30007));
    }

    @Test
    @DisplayName("读取他人目录面包屑：30004")
    void breadcrumbOfOtherUserForbidden() throws Exception {
        String testToken = login();
        String adminToken = login("admin", "Admin@123456");
        String name = "管理员目录" + System.currentTimeMillis();
        long adminFolder = createFolder(adminToken, 0, name);
        created.remove(Long.valueOf(adminFolder));
        try {
            mockMvc.perform(get("/api/v1/folders/" + adminFolder + "/breadcrumb")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + testToken))
                    .andExpect(jsonPath("$.code").value(30004));
        } finally {
            mockMvc.perform(delete("/api/v1/folders/" + adminFolder)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            SysUser admin = sysUserMapper.selectOne(
                    com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, "admin"));
            folderMapper.physicalDelete(adminFolder, admin.getId());
        }
    }

    @Test
    @DisplayName("同目录同名文件夹：30005")
    void duplicateFolderName() throws Exception {
        String token = login();
        String name = "重复" + System.currentTimeMillis();
        createFolder(token, 0, name);
        mockMvc.perform(post("/api/v1/folders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", 0, "name", name))))
                .andExpect(jsonPath("$.code").value(30005));
    }
}