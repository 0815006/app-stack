package com.stack.auth.transit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stack.auth.dto.TransitEnvelope;
import com.stack.common.BusinessException;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

/**
 * 解密“RSA-OAEP 包裹 AES 密钥 + AES-256-GCM 载荷”的认证信封。
 */
@Service
public class AuthEnvelopeService {

    private static final int AES_KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final OAEPParameterSpec OAEP_SPEC = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private final TransitKeyProvider keyProvider;
    private final ObjectMapper objectMapper;

    public AuthEnvelopeService(TransitKeyProvider keyProvider, ObjectMapper objectMapper) {
        this.keyProvider = keyProvider;
        this.objectMapper = objectMapper;
    }

    public <T> T decrypt(TransitEnvelope envelope, Class<T> payloadType) {
        if (envelope == null || !keyProvider.getKeyId().equals(envelope.kid())
                || isBlank(envelope.wrappedKey()) || isBlank(envelope.iv()) || isBlank(envelope.ciphertext())) {
            throw invalidEnvelope();
        }
        try {
            byte[] wrappedKey = Base64.getDecoder().decode(envelope.wrappedKey());
            byte[] iv = Base64.getDecoder().decode(envelope.iv());
            byte[] ciphertext = Base64.getDecoder().decode(envelope.ciphertext());
            if (iv.length != IV_BYTES) {
                throw invalidEnvelope();
            }

            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.DECRYPT_MODE, keyProvider.getPrivateKey(), OAEP_SPEC);
            byte[] aesKey = rsa.doFinal(wrappedKey);
            if (aesKey.length != AES_KEY_BYTES) {
                throw invalidEnvelope();
            }

            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            byte[] plaintext = aes.doFinal(ciphertext);
            return objectMapper.readValue(new String(plaintext, StandardCharsets.UTF_8), payloadType);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalidEnvelope();
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private BusinessException invalidEnvelope() {
        return new BusinessException(40003, "认证数据解密失败");
    }
}
