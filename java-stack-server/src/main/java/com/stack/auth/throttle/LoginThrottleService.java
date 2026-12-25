package com.stack.auth.throttle;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.stack.common.BusinessException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * 在内存中限制同一员工号和同一客户端地址的连续登录失败。
 */
@Service
public class LoginThrottleService {

    private static final int ACCOUNT_LIMIT = 5;
    private static final Duration ACCOUNT_LOCK = Duration.ofMinutes(15);
    private static final int ADDRESS_LIMIT = 20;
    private static final Duration ADDRESS_LOCK = Duration.ofMinutes(5);

    private final Clock clock;
    private final Cache<String, FailureState> failures;

    public LoginThrottleService() {
        this(Clock.systemUTC());
    }

    LoginThrottleService(Clock clock) {
        this.clock = clock;
        this.failures = Caffeine.newBuilder()
                .maximumSize(100_000)
                .expireAfterAccess(Duration.ofHours(1))
                .build();
    }

    public void checkAllowed(String accountKey, String clientAddress) {
        Instant now = clock.instant();
        FailureState account = failures.getIfPresent(accountKey(accountKey));
        if (account != null && account.blockedUntil() != null && account.blockedUntil().isAfter(now)) {
            throw new BusinessException(42301, "账户已锁定，请稍后重试");
        }
        FailureState address = failures.getIfPresent(addressKey(clientAddress));
        if (address != null && address.blockedUntil() != null && address.blockedUntil().isAfter(now)) {
            throw new BusinessException(42901, "登录尝试过于频繁，请稍后重试");
        }
    }

    public void recordFailure(String accountKey, String clientAddress) {
        record(accountKey(accountKey), ACCOUNT_LIMIT, ACCOUNT_LOCK, ACCOUNT_LOCK);
        record(addressKey(clientAddress), ADDRESS_LIMIT, ADDRESS_LOCK, ADDRESS_LOCK);
    }

    public void recordSuccess(String accountKey, String clientAddress) {
        failures.invalidate(accountKey(accountKey));
        failures.invalidate(addressKey(clientAddress));
    }

    private void record(String key, int limit, Duration lockDuration, Duration windowDuration) {
        Instant now = clock.instant();
        failures.asMap().compute(key, (ignored, current) -> {
            int count = current == null || isExpired(current, now, windowDuration) ? 1 : current.count() + 1;
            Instant blockedUntil = count >= limit ? now.plus(lockDuration) : null;
            return new FailureState(count, blockedUntil, now);
        });
    }

    private boolean isExpired(FailureState state, Instant now, Duration windowDuration) {
        return state.blockedUntil() != null
                ? !state.blockedUntil().isAfter(now)
                : state.updatedAt().plus(windowDuration).isBefore(now);
    }

    private String accountKey(String accountKey) {
        return "account:" + (accountKey == null ? "" : accountKey);
    }

    private String addressKey(String clientAddress) {
        return "address:" + (clientAddress == null ? "" : clientAddress);
    }

    private record FailureState(int count, Instant blockedUntil, Instant updatedAt) {
    }
}
