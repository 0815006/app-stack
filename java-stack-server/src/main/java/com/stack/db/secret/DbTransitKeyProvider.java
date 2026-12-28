package com.stack.db.secret;

import com.stack.config.DbToolsProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * 读取数据库凭据上行加密使用的 RSA 密钥对。
 */
@Component
public class DbTransitKeyProvider {

    private final DbToolsProperties properties;
    private PublicKey publicKey;
    private PrivateKey privateKey;
    private String publicKeyBase64;

    public DbTransitKeyProvider(DbToolsProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void validate() {
        DbToolsProperties.Transit transit = properties.getTransit();
        if (transit == null || isBlank(transit.getRsaPublicKey()) || isBlank(transit.getRsaPrivateKey())) {
            throw new IllegalStateException("缺少 stack.db-tools.transit 固定密钥配置");
        }
        try {
            byte[] publicBytes = decode(transit.getRsaPublicKey());
            byte[] privateBytes = decode(transit.getRsaPrivateKey());
            PublicKey parsedPublic = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(publicBytes));
            PrivateKey parsedPrivate = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
            if (!(parsedPublic instanceof RSAPublicKey rsaPublic) || !(parsedPrivate instanceof RSAPrivateKey rsaPrivate)
                    || !rsaPublic.getModulus().equals(rsaPrivate.getModulus())) {
                throw new IllegalStateException("stack.db-tools.transit 公钥和私钥不匹配");
            }
            this.publicKey = parsedPublic;
            this.privateKey = parsedPrivate;
            this.publicKeyBase64 = Base64.getEncoder().encodeToString(publicBytes);
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("stack.db-tools.transit 密钥解析失败", exception);
        }
    }

    public String getKeyId() {
        return properties.getTransit().getKeyId();
    }

    public String getPublicKeyBase64() {
        return publicKeyBase64;
    }

    public PrivateKey getPrivateKey() {
        return privateKey;
    }

    private static byte[] decode(String value) {
        return Base64.getDecoder().decode(value.replaceAll("\\s", ""));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
