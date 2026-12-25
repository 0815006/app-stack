package com.stack.auth.transit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stack.auth.dto.TransitEnvelope;
import com.stack.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthEnvelopeServiceTest {

    private static final String KID = "test-key-v1";
    private static final OAEPParameterSpec OAEP = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private KeyPair keyPair;
    private AuthEnvelopeService service;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        TransitKeyProvider provider = new TransitKeyProvider(
                KID,
                Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()),
                Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()));
        provider.validate();
        service = new AuthEnvelopeService(provider, new ObjectMapper());
    }

    @Test
    void shouldDecryptRsaOaepAndAesGcmEnvelope() throws Exception {
        TestPayload payload = new TestPayload("LOGIN", "challenge-token", "2036377", "ValidPass1!");
        TransitEnvelope envelope = encrypt(KID, payload);

        TestPayload decrypted = service.decrypt(envelope, TestPayload.class);

        assertThat(decrypted).isEqualTo(payload);
    }

    @Test
    void shouldRejectWrongKeyIdTamperingAndMissingKeyConfiguration() throws Exception {
        TransitEnvelope valid = encrypt(KID, new TestPayload("LOGIN", "c", "2036377", "ValidPass1!"));
        TransitEnvelope wrongKid = new TransitEnvelope("other", valid.challengeToken(), valid.wrappedKey(),
                valid.iv(), valid.ciphertext());
        byte[] ciphertext = Base64.getDecoder().decode(valid.ciphertext());
        ciphertext[0] ^= 1;
        TransitEnvelope tampered = new TransitEnvelope(KID, valid.challengeToken(), valid.wrappedKey(), valid.iv(),
                Base64.getEncoder().encodeToString(ciphertext));

        assertThatThrownBy(() -> service.decrypt(wrongKid, TestPayload.class))
                .isInstanceOf(BusinessException.class)
                .hasMessage("认证数据解密失败");
        assertThatThrownBy(() -> service.decrypt(tampered, TestPayload.class))
                .isInstanceOf(BusinessException.class)
                .hasMessage("认证数据解密失败");
        assertThatThrownBy(() -> new TransitKeyProvider("", "", "").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("stack.auth.transit");
    }

    private TransitEnvelope encrypt(String kid, TestPayload payload) throws Exception {
        byte[] aesKey = new byte[32];
        byte[] iv = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(aesKey);
        random.nextBytes(iv);

        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(128, iv));
        byte[] ciphertext = aes.doFinal(new ObjectMapper().writeValueAsBytes(payload));

        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
        rsa.init(Cipher.ENCRYPT_MODE, keyPair.getPublic(), OAEP);
        byte[] wrappedKey = rsa.doFinal(aesKey);

        return new TransitEnvelope(
                kid,
                payload.challengeToken(),
                Base64.getEncoder().encodeToString(wrappedKey),
                Base64.getEncoder().encodeToString(iv),
                Base64.getEncoder().encodeToString(ciphertext));
    }

    record TestPayload(String purpose, String challengeToken, String empNo, String password) {
    }
}
