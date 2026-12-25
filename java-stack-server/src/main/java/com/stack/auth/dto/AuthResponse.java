package com.stack.auth.dto;

/**
 * 认证接口响应模型，不包含密码或密码哈希。
 */
public final class AuthResponse {

    private AuthResponse() {
    }

    public record CurrentUser(boolean authenticated, User user) {

        public static CurrentUser guest() {
            return new CurrentUser(false, null);
        }

        public static CurrentUser authenticated(String empNo, String name) {
            return new CurrentUser(true, new User(empNo, name));
        }
    }

    public record User(String empNo, String name) {
    }
}
