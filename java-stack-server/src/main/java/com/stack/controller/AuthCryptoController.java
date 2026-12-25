package com.stack.controller;

import com.stack.auth.challenge.AuthChallengeService;
import com.stack.auth.challenge.AuthPurpose;
import com.stack.auth.transit.TransitKeyProvider;
import com.stack.common.BusinessException;
import com.stack.common.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供认证传输公钥、一次性挑战值和 CSRF 令牌。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthCryptoController {

    private final TransitKeyProvider keyProvider;
    private final AuthChallengeService challengeService;

    public AuthCryptoController(TransitKeyProvider keyProvider, AuthChallengeService challengeService) {
        this.keyProvider = keyProvider;
        this.challengeService = challengeService;
    }

    @GetMapping("/transit-key")
    public Result<TransitKey> transitKey() {
        return Result.success(new TransitKey(
                keyProvider.getKeyId(),
                "RSA-OAEP-SHA-256/AES-256-GCM",
                keyProvider.getPublicKeySpkiBase64()));
    }

    @PostMapping("/challenge")
    public Result<IssuedChallenge> challenge(@Valid @RequestBody ChallengeRequest request) {
        AuthChallengeService.IssuedChallenge issued = challengeService.issue(request.purpose());
        return Result.success(new IssuedChallenge(issued.token(), issued.expiresAt()));
    }

    @GetMapping("/csrf")
    public Result<CsrfConfiguration> csrf(CsrfToken token) {
        return Result.success(new CsrfConfiguration(token.getHeaderName(), token.getToken()));
    }

    public record ChallengeRequest(@NotNull(message = "用途不能为空") AuthPurpose purpose) {
    }

    public record TransitKey(String kid, String algorithm, String publicKeySpki) {
    }

    public record IssuedChallenge(String challengeToken, java.time.LocalDateTime expiresAt) {
    }

    public record CsrfConfiguration(String headerName, String token) {
    }
}
