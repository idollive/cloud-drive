package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.service.RecycleService;
import com.duan.clouddrive.service.StorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** 回收站 30 天保留期的真实 MySQL/S3 验收。 */
@SpringBootTest
class RecycleCleanupIntegrationTest {

    @Autowired private RecycleService recycleService;
    @Autowired private FileInfoMapper fileInfoMapper;
    @Autowired private SysUserMapper sysUserMapper;
    @Autowired private StorageService storageService;

    private Long userId;
    private final List<Long> fileIds = new ArrayList<>();
    private final List<String> objectKeys = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long id : fileIds) {
            fileInfoMapper.physicalDelete(id, userId);
        }
        for (String key : objectKeys) {
            try {
                if (storageService.exists(key)) {
                    storageService.delete(key);
                }
            } catch (RuntimeException ignored) {
                // 清理失败不影响已完成的业务断言。
            }
        }
        if (userId != null) {
            sysUserMapper.deleteById(userId);
        }
    }

    @Test
    @DisplayName("真实数据库：31 天前文件被清理，未到期和已恢复文件保留且配额只扣到期项")
    void cleansOnlyExpiredRowsAndReleasesQuota() {
        SysUser user = new SysUser();
        user.setUsername("rc" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        user.setPassword("unused");
        user.setNickname("回收站测试");
        user.setRole("USER");
        user.setStatus(1);
        user.setTokenVersion(0);
        user.setQuotaBytes(10000L);
        user.setUsedBytes(600L);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        sysUserMapper.insert(user);
        userId = user.getId();

        FileInfo expired = insertFile("expired", 100L, 1, LocalDateTime.now().minusDays(31));
        FileInfo fresh = insertFile("fresh", 200L, 1, LocalDateTime.now().minusDays(1));
        FileInfo restored = insertFile("restored", 300L, 0, LocalDateTime.now().minusDays(31));

        int cleaned = recycleService.cleanupExpired();

        assertThat(cleaned).isEqualTo(1);
        assertThat(fileInfoMapper.selectAnyById(expired.getId(), userId)).isNull();
        assertThat(fileInfoMapper.selectAnyById(fresh.getId(), userId)).isNotNull();
        assertThat(fileInfoMapper.selectAnyById(restored.getId(), userId)).isNotNull();
        assertThat(sysUserMapper.selectById(userId).getUsedBytes()).isEqualTo(500L);
        assertThat(storageService.exists(expired.getObjectKey())).isFalse();
        assertThat(storageService.exists(fresh.getObjectKey())).isTrue();
    }

    private FileInfo insertFile(String marker, long size, int deleted, LocalDateTime deletedTime) {
        String key = "test/recycle/" + marker + "-" + UUID.randomUUID();
        byte[] content = marker.getBytes(StandardCharsets.UTF_8);
        storageService.putObject(key, new ByteArrayInputStream(content), content.length, "text/plain");
        objectKeys.add(key);
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(0L);
        file.setName(marker + ".txt");
        file.setExt("txt");
        file.setSize(size);
        file.setSha256("0".repeat(64));
        file.setObjectKey(key);
        file.setMimeType("text/plain");
        file.setCurrentVersion(1);
        file.setIsDeleted(deleted);
        file.setDeletedTime(deletedTime);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        fileIds.add(file.getId());
        return file;
    }
}
