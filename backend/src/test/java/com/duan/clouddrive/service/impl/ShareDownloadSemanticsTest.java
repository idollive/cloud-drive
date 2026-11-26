package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.ShareAccessLogMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.RedisFailurePolicy;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.SysConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShareDownloadSemanticsTest {

    private ShareLinkMapper shareLinkMapper;
    private FileInfoMapper fileInfoMapper;
    private StorageService storageService;
    private ShareServiceImpl service;

    @BeforeEach
    void setUp() {
        shareLinkMapper = mock(ShareLinkMapper.class);
        fileInfoMapper = mock(FileInfoMapper.class);
        storageService = mock(StorageService.class);
        AppProperties properties = new AppProperties();
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.increment(anyString())).thenReturn(1L);
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        service = new ShareServiceImpl(shareLinkMapper, mock(ShareAccessLogMapper.class),
                mock(FileVersionMapper.class), fileInfoMapper, mock(FolderMapper.class), mock(SysUserMapper.class),
                storageService, mock(OperationLogService.class), redisTemplate, mock(PasswordEncoder.class),
                properties, mock(SysConfigService.class), new RedisFailurePolicy(properties), mock(UploadPolicy.class));

        ShareLink link = new ShareLink();
        link.setId(1L);
        link.setUserId(20L);
        link.setTargetType(1);
        link.setTargetId(10L);
        link.setShareCode("code");
        link.setPermission("DOWNLOAD");
        link.setStatus(1);
        when(shareLinkMapper.selectByCode("code")).thenReturn(link);
        FileInfo file = new FileInfo();
        file.setId(10L);
        file.setUserId(20L);
        file.setName("a.txt");
        file.setObjectKey("aa/bb/key");
        when(fileInfoMapper.selectById(10L)).thenReturn(file);
    }

    @Test
    @DisplayName("签名 URL 生成失败时不消耗下载次数")
    void signatureFailureDoesNotConsumeDownload() {
        when(storageService.presignGetUrl(anyString(), any(Duration.class), anyString()))
                .thenThrow(new BusinessException(ResultCode.STORAGE_ERROR));

        assertThatThrownBy(() -> service.downloadUrl("code", null, null))
                .isInstanceOf(BusinessException.class);

        verify(shareLinkMapper, never()).increaseDownloadCountWithinLimit(1L);
    }

    @Test
    @DisplayName("签名 URL 成功后才原子增加下载次数")
    void signatureSuccessThenIncreasesDownload() {
        when(storageService.presignGetUrl(anyString(), any(Duration.class), anyString()))
                .thenReturn("http://localhost/signed");
        when(shareLinkMapper.increaseDownloadCountWithinLimit(1L)).thenReturn(1);

        String url = service.downloadUrl("code", null, null);

        assertThat(url).isEqualTo("http://localhost/signed");
        InOrder order = inOrder(storageService, shareLinkMapper);
        order.verify(storageService).presignGetUrl(anyString(), any(Duration.class), anyString());
        order.verify(shareLinkMapper).increaseDownloadCountWithinLimit(1L);
    }
}
