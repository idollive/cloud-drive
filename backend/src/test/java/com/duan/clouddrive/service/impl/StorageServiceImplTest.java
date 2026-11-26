package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class StorageServiceImplTest {

    @Test
    @DisplayName("S3 客户端断连统一映射为 50001 存储不可用")
    void sdkConnectionFailureMapsToStorageError() {
        S3Client client = mock(S3Client.class);
        doThrow(SdkClientException.create("connection refused")).when(client)
                .putObject(any(PutObjectRequest.class), any(RequestBody.class));
        StorageServiceImpl service = new StorageServiceImpl(client, mock(S3Presigner.class), new AppProperties());

        assertThatThrownBy(() -> service.putObject("key", new ByteArrayInputStream(new byte[]{1}), 1, "text/plain"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> org.assertj.core.api.Assertions.assertThat(error.getResultCode())
                                .isEqualTo(ResultCode.STORAGE_ERROR));
    }
}
