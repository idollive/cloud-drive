package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.UploadCheckRequest;
import com.duan.clouddrive.dto.UploadInitRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.SysUser;
import com.duan.clouddrive.entity.UploadChunk;
import com.duan.clouddrive.entity.UploadTask;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.UploadChunkMapper;
import com.duan.clouddrive.mapper.UploadTaskMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.UploadService;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.UploadCheckVO;
import com.duan.clouddrive.vo.UploadInitVO;
import com.duan.clouddrive.vo.UploadStatusVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UploadServiceImpl implements UploadService {

    private static final int MIN_CHUNK_SIZE = 262144;

    private final FileInfoMapper fileInfoMapper;
    private final FolderMapper folderMapper;
    private final SysUserMapper sysUserMapper;
    private final UploadTaskMapper uploadTaskMapper;
    private final UploadChunkMapper uploadChunkMapper;
    private final StorageService storageService;
    private final OperationLogService operationLogService;
    private final AppProperties appProperties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UploadCheckVO check(UploadCheckRequest request) {
        Long userId = SecurityUtils.currentUserId();
        String sha = request.getSha256().toLowerCase();
        long folderId = request.getFolderId() == null ? 0L : request.getFolderId();
        checkFolder(userId, folderId);
        FileInfo source = findSource(userId, sha, request.getSize());
        if (source == null) {
            return new UploadCheckVO(false, null, null);
        }
        ensureNameAvailable(userId, folderId, request.getName(), null);
        SysUser user = requireUser(userId);
        ensureQuota(user, request.getSize());
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(folderId);
        file.setName(request.getName());
        file.setExt(extOf(request.getName()));
        file.setSize(request.getSize());
        file.setSha256(sha);
        file.setObjectKey(source.getObjectKey());
        file.setMimeType(mimeOf(request.getName()));
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        if (sysUserMapper.increaseUsedBytesWithinQuota(userId, request.getSize()) == 0) {
            // 并发秒传可能在前置检查后被别的请求占满配额，此处以条件更新兜底并回滚。
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
        operationLogService.record(userId, "file", "fast-upload", "file", file.getId(),
                "秒传文件:" + request.getName());
        return new UploadCheckVO(true, file.getId(), file.getObjectKey());
    }

    @Override
    public UploadInitVO init(UploadInitRequest request) {
        Long userId = SecurityUtils.currentUserId();
        SysUser user = requireUser(userId);
        if (request.getFileSize() > appProperties.getQuota().getMaxFileSize()) {
            throw new BusinessException(ResultCode.FILE_TOO_LARGE);
        }
        long folderId = request.getFolderId() == null ? 0L : request.getFolderId();
        checkFolder(userId, folderId);
        ensureQuota(user, request.getFileSize());
        int chunkSize = normalizeChunkSize(request.getChunkSize() == null ? 0 : request.getChunkSize());
        int totalChunks = (int) ((request.getFileSize() + chunkSize - 1) / chunkSize);
        LocalDateTime now = LocalDateTime.now();
        UploadTask task = new UploadTask();
        task.setUploadId(UUID.randomUUID().toString());
        task.setUserId(userId);
        task.setFileName(request.getFileName());
        task.setFileSha256(request.getSha256().toLowerCase());
        task.setFileSize(request.getFileSize());
        task.setChunkSize(chunkSize);
        task.setTotalChunks(totalChunks);
        task.setUploadedChunks(0);
        task.setTargetFolderId(folderId);
        task.setStatus(0);
        task.setExpireTime(now.plusHours(appProperties.getUpload().getExpireHours()));
        task.setCreateTime(now);
        task.setUpdateTime(now);
        uploadTaskMapper.insert(task);
        return new UploadInitVO(task.getUploadId(), chunkSize, totalChunks, List.of(), task.getExpireTime());
    }

    @Override
    public UploadStatusVO status(String uploadId) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        ensureActive(task);
        List<Integer> uploaded;
        if (task.getStatus() != null && task.getStatus() == 1) {
            uploaded = java.util.stream.IntStream.range(0, task.getTotalChunks()).boxed().toList();
        } else {
            uploaded = uploadChunkMapper.selectByUploadId(uploadId).stream()
                    .map(UploadChunk::getChunkIndex).sorted().toList();
        }
        return new UploadStatusVO(uploadId, task.getStatus(), task.getTotalChunks(), uploaded, task.getExpireTime());
    }

    @Override
    public UploadStatusVO uploadChunk(String uploadId, int chunkIndex, MultipartFile chunk, String chunkSha256) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        ensureActive(task);
        if (chunkIndex < 0 || chunkIndex >= task.getTotalChunks()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "分片序号不合法");
        }
        long expectedSize = expectedChunkSize(task, chunkIndex);
        if (chunk == null || chunk.isEmpty() || chunk.getSize() != expectedSize) {
            throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
        }
        byte[] bytes;
        try {
            bytes = chunk.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "读取分片失败");
        }
        String digest = sha256Hex(bytes);
        if (StringUtils.hasText(chunkSha256) && !chunkSha256.equalsIgnoreCase(digest)) {
            throw new BusinessException(ResultCode.UPLOAD_HASH_MISMATCH);
        }
        String key = "chunks/" + uploadId + "/" + chunkIndex;
        storageService.putObject(key, new ByteArrayInputStream(bytes), bytes.length, "application/octet-stream");
        UploadChunk existing = uploadChunkMapper.selectOne(Wrappers.<UploadChunk>lambdaQuery()
                .eq(UploadChunk::getUploadId, uploadId)
                .eq(UploadChunk::getChunkIndex, chunkIndex));
        if (existing == null) {
            UploadChunk record = new UploadChunk();
            record.setUploadId(uploadId);
            record.setChunkIndex(chunkIndex);
            record.setChunkSize(bytes.length);
            record.setChunkSha256(digest);
            record.setTempObjectKey(key);
            record.setStatus(1);
            record.setCreateTime(LocalDateTime.now());
            uploadChunkMapper.insert(record);
        } else {
            existing.setChunkSize(bytes.length);
            existing.setChunkSha256(digest);
            existing.setTempObjectKey(key);
            existing.setStatus(1);
            uploadChunkMapper.updateById(existing);
        }
        uploadTaskMapper.refreshUploadedChunks(uploadId);
        List<Integer> uploaded = uploadChunkMapper.selectByUploadId(uploadId).stream()
                .map(UploadChunk::getChunkIndex).sorted().toList();
        return new UploadStatusVO(uploadId, task.getStatus(), task.getTotalChunks(), uploaded, task.getExpireTime());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO merge(String uploadId) {
        Long userId = SecurityUtils.currentUserId();
        UploadTask task = requireTask(userId, uploadId);
        if (task.getStatus() != null && task.getStatus() == 1) {
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND, "上传会话已完成");
        }
        ensureActive(task);
        List<UploadChunk> chunks = new ArrayList<>(uploadChunkMapper.selectByUploadId(uploadId));
        if (chunks.size() != task.getTotalChunks()) {
            throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
        }
        chunks.sort(Comparator.comparing(UploadChunk::getChunkIndex));
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i).getChunkIndex() != i) {
                throw new BusinessException(ResultCode.UPLOAD_CHUNK_INCOMPLETE);
            }
        }
        long folderId = task.getTargetFolderId() == null ? 0L : task.getTargetFolderId();
        checkFolder(userId, folderId);
        ensureNameAvailable(userId, folderId, task.getFileName(), null);
        SysUser user = requireUser(userId);
        ensureQuota(user, task.getFileSize());
        String sha = task.getFileSha256().toLowerCase();
        String objectKey = objectKeyOf(sha);
        String mime = mimeOf(task.getFileName());
        // 先合并到私有临时键并校验 SHA-256，校验通过后才写入内容寻址的正式键；
        // 这样即使最终对象已被其他用户的同内容文件占用，也不会在校验失败时误删共享对象。
        String tempKey = "tmp/merge/" + uploadId + "-" + UUID.randomUUID();
        List<String> keys = chunks.stream().map(UploadChunk::getTempObjectKey).toList();
        try (ChunkInputStream source = new ChunkInputStream(keys, storageService);
             DigestInputStream digest = new DigestInputStream(source, messageDigest())) {
            storageService.putObject(tempKey, digest, task.getFileSize(), mime);
            String actual = HexFormat.of().formatHex(digest.getMessageDigest().digest());
            if (!actual.equalsIgnoreCase(task.getFileSha256())) {
                throw new BusinessException(ResultCode.UPLOAD_HASH_MISMATCH);
            }
            storageService.copyObject(tempKey, objectKey, task.getFileSize(), mime);
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "分片合并失败");
        } finally {
            safeDelete(tempKey);
        }
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(folderId);
        file.setName(task.getFileName());
        file.setExt(extOf(task.getFileName()));
        file.setSize(task.getFileSize());
        file.setSha256(sha);
        file.setObjectKey(objectKey);
        file.setMimeType(mimeOf(task.getFileName()));
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        if (sysUserMapper.increaseUsedBytesWithinQuota(userId, task.getFileSize()) == 0) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
        task.setStatus(1);
        task.setUploadedChunks(task.getTotalChunks());
        task.setUpdateTime(LocalDateTime.now());
        uploadTaskMapper.updateById(task);
        uploadChunkMapper.delete(Wrappers.<UploadChunk>lambdaQuery().eq(UploadChunk::getUploadId, uploadId));
        storageService.deleteAll(chunks.stream().map(UploadChunk::getTempObjectKey).toList());
        operationLogService.record(userId, "file", "upload", "file", file.getId(),
                "上传文件:" + task.getFileName());
        return FileVO.from(file);
    }

    private void safeDelete(String key) {
        try {
            storageService.delete(key);
        } catch (RuntimeException ignored) {
            // 临时对象清理失败不掩盖主流程结果。
        }
    }

    private FileInfo findSource(Long userId, String sha, long size) {
        List<FileInfo> own = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getSha256, sha)
                .eq(FileInfo::getSize, size)
                .last("LIMIT 1"));
        if (!own.isEmpty()) {
            return own.get(0);
        }
        List<FileInfo> global = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getSha256, sha)
                .eq(FileInfo::getSize, size)
                .last("LIMIT 1"));
        return global.isEmpty() ? null : global.get(0);
    }

    private UploadTask requireTask(Long userId, String uploadId) {
        UploadTask task = uploadTaskMapper.selectByUploadId(uploadId);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND);
        }
        return task;
    }

    private void ensureActive(UploadTask task) {
        if ((task.getStatus() != null && task.getStatus() == 2)
                || task.getExpireTime() == null || task.getExpireTime().isBefore(LocalDateTime.now())) {
            if (task.getStatus() == null || task.getStatus() != 2) {
                task.setStatus(2);
                task.setUpdateTime(LocalDateTime.now());
                uploadTaskMapper.updateById(task);
            }
            throw new BusinessException(ResultCode.UPLOAD_SESSION_NOT_FOUND);
        }
    }

    private long expectedChunkSize(UploadTask task, int chunkIndex) {
        long chunkSize = task.getChunkSize();
        if (chunkIndex < task.getTotalChunks() - 1) {
            return chunkSize;
        }
        return task.getFileSize() - chunkSize * (task.getTotalChunks() - 1);
    }

    private int normalizeChunkSize(int requested) {
        int max = appProperties.getChunk().getSize();
        if (requested <= 0) {
            return max;
        }
        if (requested > max) {
            return max;
        }
        return Math.max(requested, MIN_CHUNK_SIZE);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }

    private void checkFolder(Long userId, long folderId) {
        if (folderId == 0L) {
            return;
        }
        Folder folder = folderMapper.selectById(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
    }

    private void ensureQuota(SysUser user, long size) {
        if (user.getUsedBytes() == null) {
            user.setUsedBytes(0L);
        }
        if (user.getQuotaBytes() == null || user.getUsedBytes() + size > user.getQuotaBytes()) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
    }

    private void ensureNameAvailable(Long userId, Long folderId, String name, Long excludeId) {
        Long count = fileInfoMapper.selectCount(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folderId)
                .eq(FileInfo::getName, name)
                .ne(excludeId != null, FileInfo::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.FILE_NAME_EXISTS);
        }
    }

    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase() : "";
    }

    private String mimeOf(String name) {
        String guessed = URLConnection.guessContentTypeFromName(name);
        return StringUtils.hasText(guessed) ? guessed : "application/octet-stream";
    }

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

    private MessageDigest messageDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "摘要算法不可用");
        }
    }

    /** 顺序读取多个分片对象，合并为一个输入流。 */
    private static class ChunkInputStream extends InputStream {

        private final List<String> keys;
        private final StorageService storage;
        private int index = -1;
        private InputStream current;

        ChunkInputStream(List<String> keys, StorageService storage) {
            this.keys = keys;
            this.storage = storage;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n == -1 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            while (true) {
                if (current == null) {
                    index++;
                    if (index >= keys.size()) {
                        return -1;
                    }
                    current = storage.getObject(keys.get(index));
                }
                int n = current.read(buffer, offset, length);
                if (n > 0) {
                    return n;
                }
                current.close();
                current = null;
            }
        }

        @Override
        public void close() throws IOException {
            if (current != null) {
                current.close();
            }
        }
    }
}
