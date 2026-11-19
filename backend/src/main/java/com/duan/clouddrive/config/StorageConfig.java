package com.duan.clouddrive.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * 对象存储客户端（S3 协议，兼容 SeaweedFS）。
 */
@Configuration
public class StorageConfig {

    @Bean(destroyMethod = "close")
    public S3Client s3Client(AppProperties properties) {
        AppProperties.Storage storage = properties.getStorage();
        return S3Client.builder()
                .endpointOverride(URI.create(storage.getEndpoint()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(storage.getAccessKey(), storage.getSecretKey())))
                .region(Region.of(storage.getRegion()))
                .forcePathStyle(true)
                .build();
    }

    /**
     * 签名 URL 必须按客户端可达地址签名（SigV4 把 Host 纳入签名），容器内 endpoint
     * 常为 http://seaweedfs:8333，浏览器不可达，因此配置 public-endpoint 时用它签名。
     */
    @Bean(destroyMethod = "close")
    public S3Presigner s3Presigner(AppProperties properties) {
        AppProperties.Storage storage = properties.getStorage();
        String endpoint = storage.getPublicEndpoint();
        if (endpoint == null || endpoint.isBlank()) {
            endpoint = storage.getEndpoint();
        }
        return S3Presigner.builder()
                .endpointOverride(URI.create(endpoint))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(storage.getAccessKey(), storage.getSecretKey())))
                .region(Region.of(storage.getRegion()))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }
}
