package com.stack.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 数据库工具箱配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "stack.db-tools")
public class DbToolsProperties {

    /** 连接密码落库 AES 密钥来源字符串，经 SHA-256 派生 32 字节密钥。 */
    private String secretKey;
    /** 数据库凭据上行加密 RSA 密钥对。 */
    private Transit transit = new Transit();
    private int connectTimeoutSeconds = 10;
    private int queryTimeoutSeconds = 60;
    private long maxImportBytes = 1024L * 1024 * 1024;
    private int maxConcurrentJobs = 2;
    private int sampleLimit = 20;
    private int batchSize = 500;
    private int confirmTokenSeconds = 120;

    @Data
    public static class Transit {
        private String keyId;
        private String rsaPublicKey;
        private String rsaPrivateKey;
    }
}
