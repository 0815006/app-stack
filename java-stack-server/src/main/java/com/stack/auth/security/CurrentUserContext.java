package com.stack.auth.security;

import com.stack.common.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 从服务端安全上下文读取当前认证用户。
 */
public final class CurrentUserContext {

    private CurrentUserContext() {
    }

    public static StackUserDetails requireUser() {
        return optionalUser().orElseThrow(() ->
                new BusinessException(40100, "登录已过期，请重新登录"));
    }

    public static String requireUserId() {
        return requireUser().getUserId();
    }

    public static String requireEmpNo() {
        return requireUser().getEmpNo();
    }

    public static Optional<String> optionalEmpNo() {
        return optionalUser().map(StackUserDetails::getEmpNo);
    }

    public static Optional<StackUserDetails> optionalUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof StackUserDetails principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }
}
