package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.entity.SysUser;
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
import com.duan.clouddrive.vo.ShareItemVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuestUploadStreamTest {

    private static final long MAX_FILE_SIZE = 2L * 1024 * 1024 * 1024;

    @Mock private ShareLinkMapper shareLinkMapper;
    @Mock private ShareAccessLogMapper shareAccessLogMapper;
    @Mock private FileVersionMapper fileVersionMapper;
    @Mock private FileInfoMapper fileInfoMapper;
    @Mock private FolderMapper folderMapper;
    @Mock private SysUserMapper sysUserMapper;
    @Mock private StorageService storageService;
    @Mock private OperationLogService operationLogService;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private SysConfigService sysConfigService;

    private ShareServiceImpl service;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties();
        service = new ShareServiceImpl(shareLinkMapper, shareAccessLogMapper, fileVersionMapper, fileInfoMapper,
                folderMapper, sysUserMapper, storageService, operationLogService, redisTemplate, passwordEncoder,
                properties, sysConfigService, new RedisFailurePolicy(properties), mock(UploadPolicy.class));

        ShareLink link = new ShareLink();
        link.setId(1L);
        link.setUserId(20L);
        link.setTargetType(2);
        link.setTargetId(10L);
        link.setShareCode("code");
        link.setPermission("UPLOAD");
        link.setStatus(1);
        when(shareLinkMapper.selectByCode("code")).thenReturn(link);
        Folder folder = new Folder();
        folder.setId(10L);
        folder.setUserId(20L);
        when(folderMapper.selectById(10L)).thenReturn(folder);
        SysUser owner = new SysUser();
        owner.setId(20L);
        owner.setQuotaBytes(MAX_FILE_SIZE * 2);
        owner.setUsedBytes(0L);
        when(sysUserMapper.selectById(20L)).thenReturn(owner);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        lenient().when(redisTemplate.opsForValue()).thenReturn(values);
        lenient().when(values.increment(anyString())).thenReturn(1L);
        lenient().when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        lenient().when(sysConfigService.maxFileSize()).thenReturn(MAX_FILE_SIZE);
        lenient().when(fileInfoMapper.selectCount(any())).thenReturn(0L);
        lenient().when(sysUserMapper.increaseUsedBytesWithinQuota(eq(20L), any(Long.class))).thenReturn(1);
        lenient().doAnswer(invocation -> {
            com.duan.clouddrive.entity.FileInfo info = invocation.getArgument(0);
            info.setId(101L);
            return 1;
        }).when(fileInfoMapper).insert(any(com.duan.clouddrive.entity.FileInfo.class));
    }

    @Test
    @DisplayName("游客投递：固定缓冲计算摘要、流式写临时对象并复制到正式键")
    void streamsContentAndCleansTemporaryObject() throws Exception {
        byte[] content = "stream guest upload".getBytes(StandardCharsets.UTF_8);
        StreamMultipartFile file = new StreamMultipartFile("a.txt", "text/plain", content);
        when(storageService.exists(anyString())).thenReturn(false);
        doAnswer(invocation -> {
            InputStream input = invocation.getArgument(1);
            assertThat(input.readAllBytes()).isEqualTo(content);
            return null;
        }).when(storageService).putObject(anyString(), any(InputStream.class), eq((long) content.length), eq("text/plain"));

        ShareItemVO result = service.guestUpload("code", null, file);

        ArgumentCaptor<String> tempKey = ArgumentCaptor.forClass(String.class);
        verify(storageService).putObject(tempKey.capture(), any(InputStream.class), eq((long) content.length), eq("text/plain"));
        assertThat(tempKey.getValue()).startsWith("tmp/guest/");
        verify(storageService).copyObject(eq(tempKey.getValue()), anyString(), eq((long) content.length), eq("text/plain"));
        verify(storageService).delete(tempKey.getValue());
        assertThat(file.streamOpens).isEqualTo(2);
        assertThat(result.getFileId()).isEqualTo(101L);
        assertThat(result.getSize()).isEqualTo(content.length);
    }

    @Test
    @DisplayName("游客投递：S3 写入异常仍清理临时对象，且不写文件元数据")
    void cleansTemporaryObjectWhenStorageFails() {
        StreamMultipartFile file = new StreamMultipartFile("a.txt", "text/plain",
                "failure".getBytes(StandardCharsets.UTF_8));
        when(storageService.exists(anyString())).thenReturn(false);
        doThrow(new BusinessException(ResultCode.STORAGE_ERROR)).when(storageService)
                .putObject(anyString(), any(InputStream.class), eq(7L), eq("text/plain"));

        assertThatThrownBy(() -> service.guestUpload("code", null, file))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.STORAGE_ERROR));

        verify(storageService).delete(anyString());
        verify(storageService, never()).copyObject(anyString(), anyString(), any(Long.class), anyString());
        verify(fileInfoMapper, never()).insert(any(com.duan.clouddrive.entity.FileInfo.class));
    }

    @Test
    @DisplayName("游客投递：100MB 生成流不调用 getBytes，不物化整文件数组")
    void streamsOneHundredMegabytesWithoutGetBytes() {
        long size = 100L * 1024 * 1024;
        StreamMultipartFile file = new StreamMultipartFile("large.txt", "text/plain", size);
        when(storageService.exists(anyString())).thenReturn(false);

        ShareItemVO result = service.guestUpload("code", null, file);

        assertThat(result.getSize()).isEqualTo(size);
        assertThat(file.streamOpens).isEqualTo(2);
        verify(storageService).putObject(anyString(), any(InputStream.class), eq(size), eq("text/plain"));
        verify(storageService).copyObject(anyString(), anyString(), eq(size), eq("text/plain"));
    }

    /** 测试替身：任何 getBytes 调用都会直接失败，流可重复打开以模拟 multipart 临时存储。 */
    private static final class StreamMultipartFile implements MultipartFile {
        private final String filename;
        private final String contentType;
        private final byte[] content;
        private final long generatedSize;
        private int streamOpens;

        private StreamMultipartFile(String filename, String contentType, byte[] content) {
            this.filename = filename;
            this.contentType = contentType;
            this.content = content;
            this.generatedSize = -1;
        }

        private StreamMultipartFile(String filename, String contentType, long generatedSize) {
            this.filename = filename;
            this.contentType = contentType;
            this.content = null;
            this.generatedSize = generatedSize;
        }

        @Override public String getName() { return "file"; }
        @Override public String getOriginalFilename() { return filename; }
        @Override public String getContentType() { return contentType; }
        @Override public boolean isEmpty() { return getSize() == 0; }
        @Override public long getSize() { return content == null ? generatedSize : content.length; }

        @Override
        public byte[] getBytes() {
            throw new AssertionError("生产代码不得调用 MultipartFile.getBytes()");
        }

        @Override
        public InputStream getInputStream() {
            streamOpens++;
            if (content != null) {
                return new ByteArrayInputStream(content);
            }
            return new GeneratedInputStream(generatedSize);
        }

        @Override public void transferTo(File dest) { throw new UnsupportedOperationException(); }
    }

    private static final class GeneratedInputStream extends InputStream {
        private final long size;
        private long position;

        private GeneratedInputStream(long size) {
            this.size = size;
        }

        @Override
        public int read() {
            return position++ < size ? 'a' : -1;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            if (position >= size) {
                return -1;
            }
            int count = (int) Math.min(length, size - position);
            Arrays.fill(buffer, offset, offset + count, (byte) 'a');
            position += count;
            return count;
        }
    }
}
