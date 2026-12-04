package com.duan.clouddrive.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileTag;
import com.duan.clouddrive.entity.FileTagRel;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileTagMapper;
import com.duan.clouddrive.mapper.FileTagRelMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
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
 * C5 标签与检索：标签 CRUD、文件标签、多条件检索与异常分支。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TagSearchFlowTest {

    private static final String PASSWORD = "abc123456";
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private FileInfoMapper fileInfoMapper;
    @Autowired
    private FileTagMapper fileTagMapper;
    @Autowired
    private FileTagRelMapper fileTagRelMapper;

    private final List<String> usernames = new ArrayList<>();
    private final Map<Long, Long> fileOwners = new HashMap<>();

    @AfterEach
    void cleanup() {
        for (Long fileId : fileOwners.keySet()) {
            fileTagRelMapper.delete(Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getFileId, fileId));
        }
        for (String username : usernames) {
            SysUser user = user(username);
            if (user == null) {
                continue;
            }
            for (FileTag tag : fileTagMapper.selectList(Wrappers.<FileTag>lambdaQuery()
                    .eq(FileTag::getUserId, user.getId()))) {
                fileTagRelMapper.delete(Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getTagId, tag.getId()));
            }
            fileTagMapper.delete(Wrappers.<FileTag>lambdaQuery().eq(FileTag::getUserId, user.getId()));
            for (FileInfo file : fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                    .eq(FileInfo::getUserId, user.getId()))) {
                fileTagRelMapper.delete(Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getFileId, file.getId()));
                fileInfoMapper.physicalDelete(file.getId(), user.getId());
            }
            sysUserMapper.delete(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        }
        for (Map.Entry<Long, Long> entry : fileOwners.entrySet()) {
            fileInfoMapper.physicalDelete(entry.getKey(), entry.getValue());
        }
        fileOwners.clear();
        usernames.clear();
    }

    private String uniqueUsername() {
        String username = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        usernames.add(username);
        return username;
    }

    private void register(String username) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "nickname", "标签测试", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private SysUser user(String username) {
        return sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
    }

    private FileInfo insertFile(Long userId, String name, String ext, long size, LocalDateTime createTime) {
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(0L);
        file.setName(name);
        file.setExt(ext);
        file.setSize(size);
        file.setSha256("0".repeat(64));
        file.setObjectKey("test/c5/" + UUID.randomUUID());
        file.setMimeType("application/octet-stream");
        file.setCurrentVersion(1);
        file.setCreateTime(createTime);
        file.setUpdateTime(createTime);
        fileInfoMapper.insert(file);
        fileOwners.put(file.getId(), userId);
        return file;
    }

    private long createTag(String token, String name, String color) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("color", color);
        MvcResult result = mockMvc.perform(post("/api/v1/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value(name))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    private void setTags(String token, Long fileId, List<Long> tagIds, int expectedCode) throws Exception {
        mockMvc.perform(put("/api/v1/files/" + fileId + "/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("tagIds", tagIds))))
                .andExpect(jsonPath("$.code").value(expectedCode));
    }

    @Test
    @DisplayName("标签 CRUD：新建 → 重名 30014 → 列表 fileCount → 编辑 → 删除")
    void tagCrud() throws Exception {
        String username = uniqueUsername();
        register(username);
        String token = login(username);

        mockMvc.perform(get("/api/v1/tags").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(0));

        long tagId = createTag(token, "学习资料", "#409EFF");

        mockMvc.perform(post("/api/v1/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "学习资料"))))
                .andExpect(jsonPath("$.code").value(30014));

        mockMvc.perform(get("/api/v1/tags").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("学习资料"))
                .andExpect(jsonPath("$.data[0].color").value("#409EFF"))
                .andExpect(jsonPath("$.data[0].fileCount").value(0));

        mockMvc.perform(put("/api/v1/tags/" + tagId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "改名标签"))))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("改名标签"));

        mockMvc.perform(delete("/api/v1/tags/" + tagId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/tags").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("文件标签 + 多条件检索：keyword/type/tagId/大小/时间/分页 clamp/软删除/删标签")
    void fileTagsAndSearch() throws Exception {
        String username = uniqueUsername();
        register(username);
        String token = login(username);
        SysUser owner = user(username);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        FileInfo pdf = insertFile(owner.getId(), "季度报告.pdf", "pdf", 1200L, now.minusDays(1));
        FileInfo txt = insertFile(owner.getId(), "季度报告.txt", "txt", 2400L, now.minusDays(2));
        FileInfo png = insertFile(owner.getId(), "团队图片.png", "png", 300000L, now.minusDays(3));

        long tagA = createTag(token, "重要", null);
        createTag(token, "归档", "#67C23A");

        setTags(token, pdf.getId(), List.of(tagA), 0);
        mockMvc.perform(get("/api/v1/files/" + pdf.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tags[0].name").value("重要"));
        mockMvc.perform(get("/api/v1/tags").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data[0].fileCount").value(1));

        mockMvc.perform(get("/api/v1/search").param("keyword", "季度报告")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/search").param("type", "PDF")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(pdf.getId().intValue()));
        mockMvc.perform(get("/api/v1/search").param("type", ".txt")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(txt.getId().intValue()));

        mockMvc.perform(get("/api/v1/search").param("category", "文档")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/v1/search").param("category", "其他")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/v1/search").param("tagId", String.valueOf(tagA))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(pdf.getId().intValue()))
                .andExpect(jsonPath("$.data.records[0].tags[0].name").value("重要"));

        mockMvc.perform(get("/api/v1/search").param("sizeMin", "2000").param("sizeMax", "250000")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(txt.getId().intValue()));

        mockMvc.perform(get("/api/v1/search")
                        .param("startTime", TIME_FORMATTER.format(now.minusDays(2).minusMinutes(1)))
                        .param("endTime", TIME_FORMATTER.format(now.minusDays(1).plusMinutes(1)))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/search").param("startTime", "2026-13-99 00:00:00")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(10001));

        mockMvc.perform(get("/api/v1/search").param("page", "0").param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10));

        // 软删除后检索不再命中，标签 fileCount 归零
        mockMvc.perform(delete("/api/v1/files/" + pdf.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/search").param("keyword", "季度报告")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/v1/tags").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.data[0].fileCount").value(0));

        // 删除标签后关联消失
        mockMvc.perform(delete("/api/v1/tags/" + tagA).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(0));
        assertThat(fileTagRelMapper.selectCount(Wrappers.<FileTagRel>lambdaQuery()
                .eq(FileTagRel::getTagId, tagA))).isZero();
        assertThat(png.getId()).isNotNull();
    }

    @Test
    @DisplayName("标签异常分支：单文件 30016、他人标签 30013、他人文件 30001、标签上限 30015")
    void tagLimitsAndCrossUser() throws Exception {
        String userA = uniqueUsername();
        register(userA);
        String tokenA = login(userA);
        String userB = uniqueUsername();
        register(userB);
        String tokenB = login(userB);
        SysUser a = user(userA);
        SysUser b = user(userB);
        FileInfo fileA = insertFile(a.getId(), "A文件.txt", "txt", 100L, LocalDateTime.now().withNano(0));

        List<Long> tagIds = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            tagIds.add(createTag(tokenA, "标签" + i, null));
        }
        // 11 个标签超过单文件上限
        setTags(tokenA, fileA.getId(), tagIds, 30016);
        setTags(tokenA, fileA.getId(), tagIds.subList(0, 10), 0);
        mockMvc.perform(get("/api/v1/files/" + fileA.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(jsonPath("$.data.tags.length()").value(10));

        // 使用他人标签按不存在处理
        long otherTag = createTag(tokenB, "B标签", null);
        setTags(tokenA, fileA.getId(), List.of(otherTag), 30013);
        // 给他人文件打标签按文件不存在处理
        FileInfo fileB = insertFile(b.getId(), "B文件.txt", "txt", 100L, LocalDateTime.now().withNano(0));
        setTags(tokenA, fileB.getId(), List.of(tagIds.get(0)), 30001);

        // 补足 50 个标签后新建 → 30015
        for (int i = 12; i <= 50; i++) {
            FileTag tag = new FileTag();
            tag.setUserId(a.getId());
            tag.setName("标签" + i);
            tag.setCreateTime(LocalDateTime.now());
            fileTagMapper.insert(tag);
        }
        mockMvc.perform(post("/api/v1/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "第51个"))))
                .andExpect(jsonPath("$.code").value(30015));
    }

    @Test
    @DisplayName("未登录访问检索/标签：401 + 20002")
    void anonymousRejected() throws Exception {
        mockMvc.perform(get("/api/v1/search").param("keyword", "x"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20002));
        mockMvc.perform(get("/api/v1/tags"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(20002));
    }
}
