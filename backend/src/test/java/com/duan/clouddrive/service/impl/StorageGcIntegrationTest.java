package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.service.StorageGcService;
import com.duan.clouddrive.service.StorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** 使用真实 SeaweedFS 的孤儿对象补偿验收。 */
@SpringBootTest
class StorageGcIntegrationTest {

    private static final long TEST_USER_ID = 30001L;

    @Autowired private StorageGcService storageGcService;
    @Autowired private StorageService storageService;
    @Autowired private FileInfoMapper fileInfoMapper;
    @Autowired private AppProperties appProperties;

    private String orphanKey;
    private String referencedKey;
    private Long referencedFileId;
    private Integer originalGraceDays;

    @AfterEach
    void cleanup() {
        if (originalGraceDays != null) {
            appProperties.getStorage().setGcGraceDays(originalGraceDays);
        }
        if (referencedFileId != null) {
            fileInfoMapper.physicalDelete(referencedFileId, TEST_USER_ID);
        }
        deleteIfExists(orphanKey);
        deleteIfExists(referencedKey);
    }

    @Test
    @DisplayName("真实 S3：宽限期 0 时补偿删除孤儿对象并保留 file_info 引用对象")
    void removesManualOrphanAndKeepsReferencedObject() {
        originalGraceDays = appProperties.getStorage().getGcGraceDays();
        appProperties.getStorage().setGcGraceDays(0);
        String suffix = UUID.randomUUID().toString();
        orphanKey = "test/gc/orphan-" + suffix;
        referencedKey = "test/gc/referenced-" + suffix;
        byte[] content = "gc-integration".getBytes(StandardCharsets.UTF_8);
        storageService.putObject(orphanKey, new ByteArrayInputStream(content), content.length, "text/plain");
        storageService.putObject(referencedKey, new ByteArrayInputStream(content), content.length, "text/plain");
        FileInfo file = new FileInfo();
        file.setUserId(TEST_USER_ID);
        file.setFolderId(0L);
        file.setName("gc-referenced.txt");
        file.setExt("txt");
        file.setSize((long) content.length);
        file.setSha256("0".repeat(64));
        file.setObjectKey(referencedKey);
        file.setMimeType("text/plain");
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        referencedFileId = file.getId();

        int deleted = storageGcService.cleanupOrphans();

        assertThat(deleted).isGreaterThanOrEqualTo(1);
        assertThat(storageService.exists(orphanKey)).isFalse();
        assertThat(storageService.exists(referencedKey)).isTrue();
    }

    private void deleteIfExists(String key) {
        if (key == null) {
            return;
        }
        try {
            if (storageService.exists(key)) {
                storageService.delete(key);
            }
        } catch (RuntimeException ignored) {
            // 测试清理失败不影响已完成的业务断言。
        }
    }
}
