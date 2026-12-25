package com.stack.auth.transit;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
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
 * 读取后端 YAML 中固定的认证 RSA 密钥对。
 */
@Component
@ConfigurationProperties(prefix = "stack.auth.transit")
public class TransitKeyProvider {

    private String keyId;
    private String rsaPublicKey;
    private String rsaPrivateKey;
    private PublicKey publicKey;
    private PrivateKey privateKey;
    private String publicKeyBase64;

    public TransitKeyProvider() {
    }

    TransitKeyProvider(String keyId, String publicKey, String privateKey) {
        this.keyId = keyId;
        this.rsaPublicKey = publicKey;
        this.rsaPrivateKey = privateKey;
    }

    @PostConstruct
    public void validate() {
        if (isBlank(keyId) || isBlank(rsaPublicKey) || isBlank(rsaPrivateKey)) {
            throw new IllegalStateException("缺少 stack.auth.transit 固定密钥配置");
        }
        try {
            byte[] publicBytes = decode(rsaPublicKey);
            byte[] privateBytes = decode(rsaPrivateKey);
            PublicKey parsedPublic = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(publicBytes));
            PrivateKey parsedPrivate = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
            if (!(parsedPublic instanceof RSAPublicKey rsaPublic)
                    || !(parsedPrivate instanceof RSAPrivateKey rsaPrivate)
                    || !rsaPublic.getModulus().equals(rsaPrivate.getModulus())) {
                throw new IllegalStateException("stack.auth.transit 公钥和私钥不匹配");
            }
            this.publicKey = parsedPublic;
            this.privateKey = parsedPrivate;
            this.publicKeyBase64 = Base64.getEncoder().encodeToString(publicBytes);
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("stack.auth.transit 密钥格式非法", exception);
        }
    }

    public String getKeyId() {
        return keyId;
    }

    public String getPublicKeySpkiBase64() {
        return publicKeyBase64;
    }

    public PublicKey getPublicKey() {
        return publicKey;
    }

    public PrivateKey getPrivateKey() {
        return privateKey;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }

    public void setRsaPublicKey(String rsaPublicKey) {
        this.rsaPublicKey = rsaPublicKey;
    }

    public void setRsaPrivateKey(String rsaPrivateKey) {
        this.rsaPrivateKey = rsaPrivateKey;
    }

    private byte[] decode(String value) {
        return Base64.getDecoder().decode(value.replaceAll("\\s", ""));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @Override
    public String toString() {
        return "TransitKeyProvider{keyId='" + keyId + "', keys='[已隐藏]'}";
    }
}
