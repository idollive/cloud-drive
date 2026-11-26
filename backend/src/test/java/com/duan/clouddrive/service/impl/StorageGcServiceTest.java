package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.UploadChunkMapper;
import com.duan.clouddrive.service.StorageObjectInfo;
import com.duan.clouddrive.service.StorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StorageGcServiceTest {

    @Mock private FileInfoMapper fileInfoMapper;
    @Mock private FileVersionMapper fileVersionMapper;
    @Mock private UploadChunkMapper uploadChunkMapper;
    @Mock private StorageService storageService;

    private AppProperties properties;
    private StorageGcServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        service = new StorageGcServiceImpl(fileInfoMapper, fileVersionMapper, uploadChunkMapper,
                storageService, properties);
    }

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("每日 GC 只删除超过宽限期且无引用的对象")
    void cleanupDeletesOnlyExpiredOrphans() {
        Instant old = Instant.now().minus(10, ChronoUnit.DAYS);
        when(fileInfoMapper.selectAllObjectKeys()).thenReturn(List.of("shared"));
        when(fileVersionMapper.selectAllObjectKeys()).thenReturn(List.of());
        when(uploadChunkMapper.selectActiveObjectKeys()).thenReturn(List.of());
        when(storageService.listObjects()).thenReturn(List.of(
                new StorageObjectInfo("shared", old),
                new StorageObjectInfo("orphan-old", old),
                new StorageObjectInfo("orphan-new", Instant.now())));

        int deleted = service.cleanupOrphans();

        assertThat(deleted).isEqualTo(1);
        verify(storageService).delete("orphan-old");
        verify(storageService, never()).delete("shared");
        verify(storageService, never()).delete("orphan-new");
    }

    @Test
    @DisplayName("历史版本与活跃分片引用都阻止对象回收")
    void versionAndChunkReferencesPreventDeletion() {
        Instant old = Instant.now().minus(10, ChronoUnit.DAYS);
        when(fileInfoMapper.selectAllObjectKeys()).thenReturn(List.of());
        when(fileVersionMapper.selectAllObjectKeys()).thenReturn(List.of("version-only"));
        when(uploadChunkMapper.selectActiveObjectKeys()).thenReturn(List.of("chunks/active"));
        when(storageService.listObjects()).thenReturn(List.of(
                new StorageObjectInfo("version-only", old),
                new StorageObjectInfo("chunks/active", old)));

        assertThat(service.cleanupOrphans()).isZero();

        verify(storageService, never()).delete("version-only");
        verify(storageService, never()).delete("chunks/active");
    }

    @Test
    @DisplayName("单条回收仍检查版本引用，不能只依据 file_info")
    void singleDeleteChecksVersionReference() {
        when(fileInfoMapper.countAnyByObjectKey("key")).thenReturn(0L);
        when(fileVersionMapper.countByObjectKey("key")).thenReturn(1L);

        service.deleteIfUnreferenced("key");

        verify(storageService, never()).delete("key");
    }

    @Test
    @DisplayName("事务未提交时不访问 S3，提交后才执行无引用回收")
    void singleDeleteRunsAfterCommit() {
        when(fileInfoMapper.countAnyByObjectKey("key")).thenReturn(0L);
        when(fileVersionMapper.countByObjectKey("key")).thenReturn(0L);
        when(uploadChunkMapper.countActiveByObjectKey("key")).thenReturn(0L);
        TransactionSynchronizationManager.initSynchronization();

        service.deleteIfUnreferenced("key");
        verify(storageService, never()).delete("key");

        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        synchronizations.forEach(TransactionSynchronization::afterCommit);
        verify(storageService).delete("key");
    }

    @Test
    @DisplayName("生产关闭开关时调度不扫描对象")
    void disabledScheduleDoesNothing() {
        properties.getStorage().setGcEnabled(false);

        service.scheduledCleanup();

        verify(storageService, never()).listObjects();
    }
}
