package com.duan.clouddrive.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 应用自定义配置（application.yml 中 app.* 节点）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Storage storage = new Storage();
    private Quota quota = new Quota();
    private Chunk chunk = new Chunk();
    private Upload upload = new Upload();

    @Data
    public static class Jwt {
        /** HS256 密钥，长度至少 32 字节 */
        private String secret;
        /** Token 有效期（分钟） */
        private long expireMinutes = 120;
    }

    @Data
    public static class Storage {
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String bucket = "cloud-drive";
        private String region = "us-east-1";
        /** 下载签名 URL 有效期（秒） */
        private int presignSeconds = 300;
    }

    @Data
    public static class Quota {
        /** 新用户默认配额（字节） */
        private long defaultBytes = 5368709120L;
        /** 单文件大小上限（字节） */
        private long maxFileSize = 2147483648L;
    }

    @Data
    public static class Upload {
        /** 上传会话有效期（小时） */
        private int expireHours = 24;
    }

    @Data
    public static class Chunk {
        /** 默认分片大小（字节） */
        private int size = 5242880;
        /** 前端分片并发数（仅下发给前端） */
        private int concurrency = 3;
    }
}