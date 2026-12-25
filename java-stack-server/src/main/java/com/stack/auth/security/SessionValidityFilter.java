package com.stack.auth.security;

import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * 校验会话绝对有效期、账户状态和密码版本。
 */
public final class SessionValidityFilter extends OncePerRequestFilter {

    public static final String LOGIN_TIME_ATTRIBUTE = "stack.auth.loginTime";
    private static final Duration ABSOLUTE_TIMEOUT = Duration.ofHours(12);

    private final StackUserMapper userMapper;

    public SessionValidityFilter(StackUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof StackUserDetails principal) {
            HttpSession session = request.getSession(false);
            if (session != null && !isValid(session, principal)) {
                session.invalidate();
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isValid(HttpSession session, StackUserDetails principal) {
        Object loginTime = session.getAttribute(LOGIN_TIME_ATTRIBUTE);
        if (!(loginTime instanceof Instant instant)
                || instant.plus(ABSOLUTE_TIMEOUT).isBefore(Instant.now())) {
            return false;
        }
        StackUserEntity user = userMapper.selectById(principal.getUserId());
        return user != null
                && "ACTIVE".equals(user.getStatus())
                && Objects.equals(user.getPasswordVersion(), principal.getPasswordVersion());
    }
}
