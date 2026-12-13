package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    @DisplayName("文本类文件预览签名 URL 通过 response-content-type 补 charset=UTF-8，非文本不覆盖")
    void inlinePresignCarriesUtf8CharsetForTextFiles() {
        S3Presigner presigner = S3Presigner.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("ak", "sk")))
                .endpointOverride(java.net.URI.create("http://127.0.0.1:8333"))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        try {
            AppProperties props = new AppProperties();
            props.getStorage().setBucket("cloud-drive");
            StorageServiceImpl service = new StorageServiceImpl(mock(S3Client.class), presigner, props);

            String mdUrl = service.presignInlineUrl("a/b/readme.md", java.time.Duration.ofMinutes(5), "readme.md");
            assertThat(mdUrl).contains("response-content-type");
            assertThat(mdUrl).contains("text%2Fmarkdown");
            assertThat(mdUrl).contains("charset%3DUTF-8");

            String pngUrl = service.presignInlineUrl("a/b/p.png", java.time.Duration.ofMinutes(5), "p.png");
            assertThat(pngUrl).doesNotContain("response-content-type");
        } finally {
            presigner.close();
        }
    }
}
