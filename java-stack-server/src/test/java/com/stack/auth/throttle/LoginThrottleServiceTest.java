package com.stack.auth.throttle;

import com.stack.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginThrottleServiceTest {

    private MutableClock clock;
    private LoginThrottleService throttle;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        throttle = new LoginThrottleService(clock);
    }

    @Test
    void shouldLockAccountAfterFiveFailuresAndRecoverAfterWindow() {
        for (int i = 0; i < 5; i++) {
            throttle.checkAllowed("2036377", "192.0.2.10");
            throttle.recordFailure("2036377", "192.0.2.10");
        }

        assertThatThrownBy(() -> throttle.checkAllowed("2036377", "192.0.2.10"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账户已锁定，请稍后重试")
                .extracting("code")
                .isEqualTo(42301);

        clock.advance(Duration.ofMinutes(15).plusSeconds(1));
        assertThatCode(() -> throttle.checkAllowed("2036377", "192.0.2.10")).doesNotThrowAnyException();
    }

    @Test
    void shouldLimitAddressAfterTwentyFailuresAcrossAccounts() {
        for (int i = 0; i < 20; i++) {
            String account = String.format("100%04d", i);
            throttle.checkAllowed(account, "192.0.2.20");
            throttle.recordFailure(account, "192.0.2.20");
        }

        assertThatThrownBy(() -> throttle.checkAllowed("7654321", "192.0.2.20"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("登录尝试过于频繁，请稍后重试")
                .extracting("code")
                .isEqualTo(42901);

        clock.advance(Duration.ofMinutes(5).plusSeconds(1));
        assertThatCode(() -> throttle.checkAllowed("7654321", "192.0.2.20")).doesNotThrowAnyException();
    }

    @Test
    void shouldKeepAccountsIndependentAndClearOnSuccess() {
        for (int i = 0; i < 5; i++) {
            throttle.recordFailure("2036377", "192.0.2.30");
        }
        assertThatCode(() -> throttle.checkAllowed("7654321", "192.0.2.30"))
                .doesNotThrowAnyException();

        throttle.recordSuccess("2036377", "192.0.2.30");
        assertThatCode(() -> throttle.checkAllowed("2036377", "192.0.2.30"))
                .doesNotThrowAnyException();
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
