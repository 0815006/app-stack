package com.stack.auth.throttle;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressResolverTest {

    @Test
    void shouldIgnoreForwardedHeaderFromUntrustedClient() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("X-Forwarded-For", "198.51.100.20");

        assertThat(new ClientAddressResolver("").resolve(request)).isEqualTo("192.0.2.10");
    }

    @Test
    void shouldUseRightmostUntrustedAddressFromConfiguredProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.99, 203.0.113.7, 10.0.0.2");

        assertThat(new ClientAddressResolver("10.0.0.1,10.0.0.2").resolve(request))
                .isEqualTo("203.0.113.7");
    }
}
