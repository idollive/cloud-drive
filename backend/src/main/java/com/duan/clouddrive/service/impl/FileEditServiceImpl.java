package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.FileEditService;
import com.duan.clouddrive.service.support.FileCategorySupport;
import com.duan.clouddrive.vo.EditDraftVO;
import com.duan.clouddrive.vo.EditSessionVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 在线编辑会话：基于 Redis 的编辑锁 + 草稿。
 *
 * <p>锁 key：{@code edit:lock:file:{fileId}}，value 为 {@code userId:token}，TTL 10 分钟；
 * 草稿 key：{@code edit:draft:file:{fileId}}，JSON 存内容，TTL 7 天。草稿仅在
 * {@code draft.baseVersion == 当前版本} 时返回，避免保存出正式版本后仍提示旧草稿。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileEditServiceImpl implements FileEditService {

    private static final Duration LOCK_TTL = Duration.ofMinutes(10);
    private static final Duration DRAFT_TTL = Duration.ofDays(7);
    private static final String LOCK_PREFIX = "edit:lock:file:";
    private static final String DRAFT_PREFIX = "edit:draft:file:";

    private final FileInfoMapper fileInfoMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public EditSessionVO open(Long fileId) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireEditable(fileId, userId);
        String key = LOCK_PREFIX + fileId;
        String existing = redisTemplate.opsForValue().get(key);
        String token = UUID.randomUUID().toString();
        String value = userId + ":" + token;
        if (existing != null && !existing.startsWith(userId + ":")) {
            throw new BusinessException(ResultCode.LOCK_CONFLICT);
        }
        redisTemplate.opsForValue().set(key, value, LOCK_TTL);

        EditSessionVO vo = new EditSessionVO();
        vo.setFileId(fileId);
        vo.setName(file.getName());
        vo.setLockToken(token);
        int current = file.getCurrentVersion() == null ? 1 : file.getCurrentVersion();
        vo.setBaseVersion(current);
        EditDraftVO draft = readDraft(fileId, userId, current);
        vo.setDraft(draft);
        return vo;
    }

    @Override
    public void renew(Long fileId, String lockToken) {
        Long userId = SecurityUtils.currentUserId();
        String key = LOCK_PREFIX + fileId;
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || !value.equals(userId + ":" + lockToken)) {
            throw new BusinessException(ResultCode.LOCK_LOST);
        }
        redisTemplate.expire(key, LOCK_TTL);
    }

    @Override
    public void close(Long fileId, String lockToken) {
        Long userId = SecurityUtils.currentUserId();
        String key = LOCK_PREFIX + fileId;
        String value = redisTemplate.opsForValue().get(key);
        if (value != null && value.equals(userId + ":" + lockToken)) {
            redisTemplate.delete(key);
        }
    }

    @Override
    public String saveDraft(Long fileId, String lockToken, Integer baseVersion, String content) {
        Long userId = SecurityUtils.currentUserId();
        requireEditable(fileId, userId);
        String key = LOCK_PREFIX + fileId;
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || !value.startsWith(userId + ":")
                || (lockToken != null && !value.equals(userId + ":" + lockToken))) {
            throw new BusinessException(ResultCode.LOCK_LOST);
        }
        EditDraftVO draft = new EditDraftVO();
        draft.setUserId(userId);
        draft.setBaseVersion(baseVersion);
        draft.setContent(content);
        // 统一使用 UTC ISO 时间，保证与前端 toISOString 可比。
        draft.setSavedAt(java.time.Instant.now().toString());
        try {
            redisTemplate.opsForValue().set(DRAFT_PREFIX + fileId,
                    objectMapper.writeValueAsString(draft), DRAFT_TTL);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "草稿保存失败");
        }
        return draft.getSavedAt();
    }

    @Override
    public void deleteDraft(Long fileId) {
        Long userId = SecurityUtils.currentUserId();
        requireEditable(fileId, userId);
        redisTemplate.delete(DRAFT_PREFIX + fileId);
    }

    @Override
    public void clearDraft(Long fileId) {
        redisTemplate.delete(DRAFT_PREFIX + fileId);
    }

    private EditDraftVO readDraft(Long fileId, Long userId, int currentVersion) {
        String json = redisTemplate.opsForValue().get(DRAFT_PREFIX + fileId);
        if (json == null) {
            return null;
        }
        try {
            EditDraftVO draft = objectMapper.readValue(json, EditDraftVO.class);
            if (draft.getUserId() != null && !draft.getUserId().equals(userId)) {
                return null;
            }
            // 基线版本过期（已产生新版本）时不返回旧草稿
            if (draft.getBaseVersion() == null || draft.getBaseVersion() != currentVersion) {
                return null;
            }
            return draft;
        } catch (Exception e) {
            log.warn("解析编辑草稿失败 fileId={}", fileId, e);
            return null;
        }
    }

    private FileInfo requireEditable(Long fileId, Long userId) {
        FileInfo file = fileInfoMapper.selectById(fileId);
        if (file == null || !userId.equals(file.getUserId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        if (!FileCategorySupport.isEditable(file.getExt())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持在线编辑 md、txt、csv 文件");
        }
        return file;
    }
}
