package com.stack.db.secret;

import com.stack.auth.challenge.AuthChallengeService;
import com.stack.common.BusinessException;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import java.nio.charset.StandardCharsets;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

/**
 * 消费一次性挑战值后，用 RSA-OAEP 解密上行密码密文。
 */
@Service
public class DbPasswordTransitService {

    private static final OAEPParameterSpec OAEP_SPEC = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private final AuthChallengeService challengeService;
    private final DbTransitKeyProvider keyProvider;

    public DbPasswordTransitService(AuthChallengeService challengeService, DbTransitKeyProvider keyProvider) {
        this.challengeService = challengeService;
        this.keyProvider = keyProvider;
    }

    public String decrypt(String passwordCipherBase64, String challengeToken, DbSecretPurpose purpose, String userId) {
        if (purpose == null || userId == null || userId.isBlank()) {
            throw new BusinessException(400, "凭据用途或用户无效");
        }
        challengeService.consume(challengeToken, purpose.name(), userId);
        if (passwordCipherBase64 == null || passwordCipherBase64.isBlank()) {
            throw new BusinessException(400, "密码密文不能为空");
        }
        try {
            byte[] cipherBytes = Base64.getDecoder().decode(passwordCipherBase64);
            Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPPadding");
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getPrivateKey(), OAEP_SPEC);
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new BusinessException(400, "密码传输密文解密失败");
        }
    }
}
