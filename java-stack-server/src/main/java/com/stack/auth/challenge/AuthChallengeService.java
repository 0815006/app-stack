package com.stack.auth.challenge;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.stack.auth.entity.AuthChallengeEntity;
import com.stack.auth.mapper.AuthChallengeMapper;
import com.stack.common.BusinessException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 签发并一次性消费认证挑战值。
 */
@Service
public class AuthChallengeService {

    private static final int TOKEN_BYTES = 32;
    private static final long EXPIRES_SECONDS = 120;

    private final AuthChallengeMapper challengeMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthChallengeService(AuthChallengeMapper challengeMapper) {
        this.challengeMapper = challengeMapper;
    }

    public IssuedChallenge issue(AuthPurpose purpose) {
        return issue(purpose.name(), null);
    }

    public IssuedChallenge issue(String purpose, String userId) {
        LocalDateTime now = LocalDateTime.now();
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        AuthChallengeEntity entity = new AuthChallengeEntity();
        entity.setId(IdWorker.getIdStr());
        entity.setTokenHash(hashToken(token));
        entity.setUserId(userId);
        entity.setPurpose(purpose);
        entity.setCreateTime(now);
        entity.setExpiresAt(now.plusSeconds(EXPIRES_SECONDS));
        challengeMapper.insert(entity);
        return new IssuedChallenge(token, entity.getExpiresAt());
    }

    public void consume(String token, AuthPurpose purpose) {
        consume(token, purpose.name(), null);
    }

    public void consume(String token, String purpose, String userId) {
        if (token == null || token.isBlank()) {
            throw invalidChallenge();
        }
        int affected = userId == null
                ? challengeMapper.consume(hashToken(token), purpose, LocalDateTime.now())
                : challengeMapper.consumeBound(hashToken(token), purpose, userId, LocalDateTime.now());
        if (affected != 1) {
            throw invalidChallenge();
        }
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", exception);
        }
    }

    private BusinessException invalidChallenge() {
        return new BusinessException(40102, "挑战值无效或已过期");
    }

    public record IssuedChallenge(String token, LocalDateTime expiresAt) {
    }
}
