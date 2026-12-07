package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.FileVersionService;
import com.duan.clouddrive.service.FileEditService;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.StorageGcService;
import com.duan.clouddrive.service.support.FileCategorySupport;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.FileVersionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 文件历史版本服务实现（C4）。
 *
 * <p>版本内容与对象存储采用内容寻址（objectKey = sha256 分片路径），因此同一 objectKey 可能被
 * 多个版本共享。删除版本记录时只删除 file_version 行，不删除存储对象，避免误删其它版本仍在
 * 使用的对象；对象级 GC 属于已知技术债，后续由独立清理任务处理。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileVersionServiceImpl implements FileVersionService {

    /** 每个文件保留的版本记录条数上限（含当前版本）。 */
    private static final int MAX_VERSION_ROWS = 10;

    private final FileInfoMapper fileInfoMapper;
    private final FileVersionMapper fileVersionMapper;
    private final AppProperties appProperties;
    private final SysUserMapper sysUserMapper;
    private final StorageService storageService;
    private final OperationLogService operationLogService;
    private final StorageGcService storageGcService;
    private final FileEditService fileEditService;

    /** 版本下载签名 URL 有效期与全局配置保持一致（docs/03 §10）。 */
    private Duration presignDuration() {
        return Duration.ofSeconds(Math.max(appProperties.getStorage().getPresignSeconds(), 1));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<FileVersionVO> list(Long fileId) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, fileId);
        List<FileVersion> versions = selectVersions(fileId);
        if (versions.isEmpty()) {
            // 懒初始化：历史文件没有版本行时，把当前内容补记为一条版本快照
            insertVersion(file, currentVersionOf(file), file.getObjectKey(), file.getSize(), file.getSha256(), "初始版本");
            versions = selectVersions(fileId);
        }
        List<FileVersion> rows = versions;
        int current = currentVersionOf(file);
        return rows.stream()
                .map(version -> FileVersionVO.from(version,
                        Objects.equals(version.getVersionNo(), current)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO rollback(Long fileId, Integer versionNo) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, fileId);
        FileVersion target = requireVersion(fileId, versionNo);
        long oldSize = file.getSize() == null ? 0L : file.getSize();
        long newSize = target.getSize() == null ? 0L : target.getSize();
        // 当前内容与目标版本一致（内容寻址）时无需生成新版本，直接返回
        if (newSize == oldSize && Objects.equals(target.getSha256(), file.getSha256())) {
            return FileVO.from(file);
        }
        // 老文件可能还没有版本行，先补当前快照，保证新版本号在最大版本号基础上连续递增
        int newVersion = ensureMaxVersion(file) + 1;
        file.setObjectKey(target.getObjectKey());
        file.setSize(newSize);
        file.setSha256(target.getSha256());
        file.setCurrentVersion(newVersion);
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.updateById(file);
        insertVersion(file, newVersion, target.getObjectKey(), newSize, target.getSha256(),
                "回滚到 v" + versionNo);
        // 先按差值调整配额：增量超出配额时抛 30002，事务回滚上面的版本变更
        adjustQuota(userId, newSize - oldSize);
        trimVersions(fileId);
        operationLogService.record(userId, "file", "rollback", "file", fileId,
                "回滚文件:" + file.getName() + " 到 v" + versionNo);
        log.info("用户 {} 将文件 {} 回滚到 v{}，生成 v{}", userId, fileId, versionNo, newVersion);
        return FileVO.from(file);
    }

    @Override
    public String downloadUrl(Long fileId, Integer versionNo) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, fileId);
        FileVersion version = requireVersion(fileId, versionNo);
        return storageService.presignGetUrl(version.getObjectKey(), presignDuration(),
                versionFileName(file.getName(), versionNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO saveContent(Long fileId, byte[] content, Integer baseVersion, String remark) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, fileId);
        if (!FileCategorySupport.isEditable(file.getExt())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持在线编辑 md、txt、csv 文件");
        }
        byte[] bytes = content == null ? new byte[0] : content;
        int current = currentVersionOf(file);
        if (baseVersion != null && baseVersion.intValue() != current) {
            throw new BusinessException(ResultCode.VERSION_CONFLICT);
        }
        String sha = sha256Hex(bytes);
        if (Objects.equals(sha, file.getSha256())) {
            return FileVO.from(file);
        }
        long newSize = bytes.length;
        long oldSize = file.getSize() == null ? 0L : file.getSize();
        String objectKey = objectKeyOf(sha);
        String mime = StringUtils.hasText(file.getMimeType()) ? file.getMimeType() : "text/markdown";
        storageService.putObject(objectKey, new ByteArrayInputStream(bytes), newSize, mime);
        int newVersion = ensureMaxVersion(file) + 1;
        file.setObjectKey(objectKey);
        file.setSize(newSize);
        file.setSha256(sha);
        file.setMimeType(mime);
        file.setCurrentVersion(newVersion);
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.updateById(file);
        insertVersion(file, newVersion, objectKey, newSize, sha,
                StringUtils.hasText(remark) ? remark : "在线编辑保存");
        adjustQuota(userId, newSize - oldSize);
        trimVersions(fileId);
        // 正式保存成功后清理自动保存草稿
        fileEditService.clearDraft(fileId);
        operationLogService.record(userId, "file", "edit_save", "file", fileId,
                "在线编辑保存:" + file.getName() + " v" + newVersion);
        log.info("用户 {} 在线编辑保存文件 {}，生成 v{}", userId, fileId, newVersion);
        return FileVO.from(file);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long fileId, Integer versionNo) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, fileId);
        if (Objects.equals(versionNo, currentVersionOf(file))) {
            throw new BusinessException(ResultCode.VERSION_NOT_DELETABLE);
        }
        FileVersion version = requireVersion(fileId, versionNo);
        // 删除版本行后按 file_info + file_version + 活跃分片的全引用判断回收对象。
        fileVersionMapper.deleteById(version.getId());
        storageGcService.deleteIfUnreferenced(version.getObjectKey());
        operationLogService.record(userId, "file", "version_delete", "file", fileId,
                "删除文件版本:" + file.getName() + " v" + versionNo);
    }

    private FileInfo requireFile(Long userId, Long fileId) {
        FileInfo file = fileInfoMapper.selectById(fileId);
        if (file == null || !userId.equals(file.getUserId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        return file;
    }

    private FileVersion requireVersion(Long fileId, Integer versionNo) {
        FileVersion version = fileVersionMapper.selectOne(Wrappers.<FileVersion>lambdaQuery()
                .eq(FileVersion::getFileId, fileId)
                .eq(FileVersion::getVersionNo, versionNo));
        if (version == null) {
            throw new BusinessException(ResultCode.VERSION_NOT_FOUND);
        }
        return version;
    }

    private List<FileVersion> selectVersions(Long fileId) {
        return fileVersionMapper.selectList(Wrappers.<FileVersion>lambdaQuery()
                .eq(FileVersion::getFileId, fileId)
                .orderByDesc(FileVersion::getVersionNo));
    }

    private int currentVersionOf(FileInfo file) {
        return file.getCurrentVersion() == null ? 1 : file.getCurrentVersion();
    }

    /** 返回文件当前最大版本号；尚无版本行时先补一条当前内容快照并返回 current_version。 */
    private int ensureMaxVersion(FileInfo file) {
        FileVersion latest = fileVersionMapper.selectOne(Wrappers.<FileVersion>lambdaQuery()
                .eq(FileVersion::getFileId, file.getId())
                .orderByDesc(FileVersion::getVersionNo)
                .last("LIMIT 1"));
        if (latest == null) {
            int version = currentVersionOf(file);
            insertVersion(file, version, file.getObjectKey(), file.getSize(), file.getSha256(), "初始版本");
            return version;
        }
        return latest.getVersionNo() == null ? 0 : latest.getVersionNo();
    }

    private void insertVersion(FileInfo file, int versionNo, String objectKey, Long size, String sha256, String remark) {
        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNo(versionNo);
        version.setObjectKey(objectKey);
        version.setSize(size);
        version.setSha256(sha256);
        version.setRemark(remark);
        version.setCreateTime(LocalDateTime.now());
        fileVersionMapper.insert(version);
    }

    /** 只保留最近 MAX_VERSION_ROWS 条版本记录（版本号倒序），只删记录不删对象（GC 债见类注释）。 */
    private void trimVersions(Long fileId) {
        List<FileVersion> versions = selectVersions(fileId);
        if (versions.size() <= MAX_VERSION_ROWS) {
            return;
        }
        List<FileVersion> expired = versions.subList(MAX_VERSION_ROWS, versions.size());
        List<Long> expiredIds = expired.stream()
                .map(FileVersion::getId)
                .collect(Collectors.toList());
        fileVersionMapper.deleteByIds(expiredIds);
        expired.stream().map(FileVersion::getObjectKey).forEach(storageGcService::deleteIfUnreferenced);
        log.info("清理文件 {} 的 {} 条过期版本记录并按引用回收对象", fileId, expiredIds.size());
    }

    /** 按大小差值调整用户已用配额：变大走条件更新（不足报 30002），变小直接扣减。 */
    private void adjustQuota(Long userId, long delta) {
        if (delta == 0) {
            return;
        }
        if (delta > 0) {
            if (sysUserMapper.increaseUsedBytesWithinQuota(userId, delta) == 0) {
                throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
            }
        } else {
            sysUserMapper.decreaseUsedBytes(userId, -delta);
        }
    }

    /** 内容寻址对象键：sha256 前两位 / 次两位 / 完整 sha。 */
    private String objectKeyOf(String sha) {
        return sha.substring(0, 2) + "/" + sha.substring(2, 4) + "/" + sha;
    }

    private String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "摘要算法不可用");
        }
    }

    /** 版本下载文件名：原文件名-vN.后缀。 */
    private String versionFileName(String name, Integer versionNo) {
        if (name == null || name.isBlank()) {
            return "v" + versionNo;
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return name + "-v" + versionNo;
        }
        return name.substring(0, dot) + "-v" + versionNo + name.substring(dot);
    }
}
