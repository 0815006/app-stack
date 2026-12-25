package com.stack.auth.dto;

/**
 * 前端提交的混合加密认证信封。
 */
public record TransitEnvelope(
        String kid,
        String challengeToken,
        String wrappedKey,
        String iv,
        String ciphertext) {
}
