package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.UploadChunkMapper;
import com.duan.clouddrive.service.StorageGcService;
import com.duan.clouddrive.service.StorageObjectInfo;
import com.duan.clouddrive.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;

/** 共享对象引用回收与每日差集补偿。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageGcServiceImpl implements StorageGcService {

    private final FileInfoMapper fileInfoMapper;
    private final FileVersionMapper fileVersionMapper;
    private final UploadChunkMapper uploadChunkMapper;
    private final StorageService storageService;
    private final AppProperties appProperties;

    @Override
    @Scheduled(cron = "${app.storage.gc-cron:0 0 3 * * *}")
    public void scheduledCleanup() {
        if (!appProperties.getStorage().isGcEnabled()) {
            return;
        }
        cleanupOrphans();
    }

    @Override
    public int cleanupOrphans() {
        int graceDays = Math.max(appProperties.getStorage().getGcGraceDays(), 0);
        Instant cutoff = Instant.now().minus(graceDays, ChronoUnit.DAYS);
        Set<String> references = new HashSet<>(fileInfoMapper.selectAllObjectKeys());
        references.addAll(fileVersionMapper.selectAllObjectKeys());
        references.addAll(uploadChunkMapper.selectActiveObjectKeys());
        int scanned = 0;
        int deleted = 0;
        for (StorageObjectInfo object : storageService.listObjects()) {
            scanned++;
            if (object.key() == null || references.contains(object.key())
                    || object.lastModified() == null || !object.lastModified().isBefore(cutoff)) {
                continue;
            }
            try {
                storageService.delete(object.key());
                deleted++;
                log.info("GC 删除无引用对象: key={}, lastModified={}", object.key(), object.lastModified());
            } catch (RuntimeException e) {
                log.warn("GC 删除对象失败，等待下次补偿: key={}, cause={}", object.key(), e.getMessage());
            }
        }
        log.info("对象 GC 对账完成: scanned={}, references={}, deleted={}, graceDays={}",
                scanned, references.size(), deleted, graceDays);
        return deleted;
    }

    @Override
    public void deleteIfUnreferenced(String objectKey) {
        if (!StringUtils.hasText(objectKey)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteIfUnreferencedNow(objectKey);
                }
            });
        } else {
            deleteIfUnreferencedNow(objectKey);
        }
    }

    private void deleteIfUnreferencedNow(String objectKey) {
        long references = fileInfoMapper.countAnyByObjectKey(objectKey)
                + fileVersionMapper.countByObjectKey(objectKey)
                + uploadChunkMapper.countActiveByObjectKey(objectKey);
        if (references > 0) {
            log.debug("对象仍被引用，不执行回收: key={}, references={}", objectKey, references);
            return;
        }
        storageService.delete(objectKey);
        log.info("元数据删除后回收无引用对象: key={}", objectKey);
    }
}
