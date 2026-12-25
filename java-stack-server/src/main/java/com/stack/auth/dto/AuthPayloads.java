package com.stack.auth.dto;

/**
 * 解密后的认证请求载荷。
 */
public final class AuthPayloads {

    private AuthPayloads() {
    }

    public record LoginPayload(String challengeToken, String purpose, String empNo, String password) {

        public LoginPayload(String empNo, String password) {
            this(null, null, empNo, password);
        }
    }

    public record RegisterPayload(String challengeToken, String purpose, String empNo, String name,
                                  String password, String confirmPassword) {

        public RegisterPayload(String empNo, String name, String password, String confirmPassword) {
            this(null, null, empNo, name, password, confirmPassword);
        }
    }

    public record ChangePasswordPayload(String challengeToken, String purpose, String currentPassword,
                                        String newPassword, String confirmPassword) {

        public ChangePasswordPayload(String currentPassword, String newPassword, String confirmPassword) {
            this(null, null, currentPassword, newPassword, confirmPassword);
        }
    }
}
