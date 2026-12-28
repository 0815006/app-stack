package com.stack.db.secret;

import com.stack.config.DbToolsProperties;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 从配置读取数据库连接密码落库密钥，经 SHA-256 派生 32 字节 AES 密钥。
 */
@Component
public class DbSecretKeyProvider {

    private final SecretKey secretKey;

    public DbSecretKeyProvider(DbToolsProperties properties) {
        String source = properties.getSecretKey();
        if (source == null || source.isBlank()) {
            throw new IllegalStateException("缺少 stack.db-tools.secret-key 配置");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8));
            this.secretKey = new SecretKeySpec(digest, "AES");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", exception);
        }
    }

    public SecretKey getSecretKey() {
        return secretKey;
    }
}
