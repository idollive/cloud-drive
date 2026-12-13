package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.FileTagRelMapper;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.StorageGcService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecycleCleanupServiceTest {

    @Mock private FileInfoMapper fileInfoMapper;
    @Mock private FolderMapper folderMapper;
    @Mock private ShareLinkMapper shareLinkMapper;
    @Mock private SysUserMapper sysUserMapper;
    @Mock private OperationLogService operationLogService;
    @Mock private FileVersionMapper fileVersionMapper;
    @Mock private FileTagRelMapper fileTagRelMapper;
    @Mock private StorageGcService storageGcService;

    private AppProperties properties;
    private RecycleServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        service = new RecycleServiceImpl(fileInfoMapper, folderMapper, shareLinkMapper, sysUserMapper, operationLogService,
                fileVersionMapper, fileTagRelMapper, storageGcService, properties);
    }

    @Test
    @DisplayName("到期文件删除并扣配额，未到期与已恢复记录不处理")
    void deletesOnlyExpiredFileAndDecreasesQuota() {
        FileInfo expired = file(1L, 100L, 1, LocalDateTime.now().minusDays(31));
        FileInfo fresh = file(2L, 200L, 1, LocalDateTime.now().minusDays(1));
        FileInfo restored = file(3L, 300L, 0, LocalDateTime.now().minusDays(31));
        when(folderMapper.selectExpired(any())).thenReturn(List.of());
        when(fileInfoMapper.selectExpired(any())).thenReturn(List.of(expired, fresh, restored));
        when(fileInfoMapper.selectAnyById(1L, 20L)).thenReturn(expired);
        when(fileInfoMapper.selectAnyById(2L, 20L)).thenReturn(fresh);
        when(fileInfoMapper.selectAnyById(3L, 20L)).thenReturn(restored);

        int cleaned = service.cleanupExpired();

        assertThat(cleaned).isEqualTo(1);
        verify(fileVersionMapper).deleteByFileId(1L);
        verify(fileTagRelMapper).deleteByFileId(1L);
        verify(fileInfoMapper).physicalDelete(1L, 20L);
        verify(sysUserMapper).decreaseUsedBytes(20L, 100L);
        verify(storageGcService).deleteIfUnreferenced("key-1");
        verify(fileInfoMapper, never()).physicalDelete(2L, 20L);
        verify(fileInfoMapper, never()).physicalDelete(3L, 20L);
        verify(operationLogService).record(20L, "recycle", "auto_purge", "file", 1L,
                "回收站保留期到期自动清理");
    }

    @Test
    @DisplayName("到期文件夹复用子树物理清理并写操作日志")
    void deletesExpiredFolderTree() {
        Folder folder = new Folder();
        folder.setId(10L);
        folder.setUserId(20L);
        folder.setPath("/10/");
        folder.setDepth(1);
        folder.setIsDeleted(1);
        folder.setDeletedTime(LocalDateTime.now().minusDays(31));
        when(folderMapper.selectExpired(any())).thenReturn(List.of(folder));
        when(folderMapper.selectAnyById(10L, 20L)).thenReturn(folder);
        when(folderMapper.selectAnyByPathPrefix(20L, "/10/")).thenReturn(List.of(folder));
        when(fileInfoMapper.selectAnyByFolder(20L, 10L)).thenReturn(List.of());
        when(fileInfoMapper.selectExpired(any())).thenReturn(List.of());

        int cleaned = service.cleanupExpired();

        assertThat(cleaned).isEqualTo(1);
        verify(folderMapper).physicalDelete(10L, 20L);
        verify(operationLogService).record(20L, "recycle", "auto_purge", "folder", 10L,
                "回收站保留期到期自动清理");
    }

    @Test
    @DisplayName("生产关闭开关时调度不查询或删除记录")
    void disabledScheduleDoesNothing() {
        properties.getRecycle().setCleanupEnabled(false);

        service.scheduledCleanup();

        verify(folderMapper, never()).selectExpired(any());
        verify(fileInfoMapper, never()).selectExpired(any());
    }

    private FileInfo file(Long id, long size, int deleted, LocalDateTime deletedTime) {
        FileInfo file = new FileInfo();
        file.setId(id);
        file.setUserId(20L);
        file.setSize(size);
        file.setObjectKey("key-" + id);
        file.setIsDeleted(deleted);
        file.setDeletedTime(deletedTime);
        return file;
    }
}
