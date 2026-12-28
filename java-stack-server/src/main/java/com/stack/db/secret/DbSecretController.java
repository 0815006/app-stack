package com.stack.db.secret;

import com.stack.auth.challenge.AuthChallengeService;
import com.stack.auth.security.CurrentUserContext;
import com.stack.common.BusinessException;
import com.stack.common.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/db/secret")
public class DbSecretController {

    private final DbTransitKeyProvider keyProvider;
    private final AuthChallengeService challengeService;

    public DbSecretController(DbTransitKeyProvider keyProvider, AuthChallengeService challengeService) {
        this.keyProvider = keyProvider;
        this.challengeService = challengeService;
    }

    @GetMapping("/transit-key")
    public Result<TransitKeyResponse> transitKey() {
        CurrentUserContext.requireUserId();
        return Result.success(new TransitKeyResponse(keyProvider.getKeyId(), "RSA-OAEP-SHA-256", keyProvider.getPublicKeyBase64()));
    }

    @PostMapping("/challenge")
    public Result<ChallengeResponse> challenge(@RequestBody ChallengeRequest request) {
        String userId = CurrentUserContext.requireUserId();
        DbSecretPurpose purpose;
        try {
            purpose = DbSecretPurpose.valueOf(request.purpose());
        } catch (Exception exception) {
            throw new BusinessException(400, "不支持的凭据用途");
        }
        AuthChallengeService.IssuedChallenge issued = challengeService.issue(purpose.name(), userId);
        return Result.success(new ChallengeResponse(issued.token(), issued.expiresAt()));
    }

    public record TransitKeyResponse(String kid, String algorithm, String publicKeySpki) {
    }

    public record ChallengeRequest(String purpose) {
    }

    public record ChallengeResponse(String challengeToken, LocalDateTime expiresAt) {
    }
}
