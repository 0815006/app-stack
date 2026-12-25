package com.stack.auth.throttle;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 仅当直接连接方位于显式配置的可信代理列表中时解析转发地址。
 */
@Component
public class ClientAddressResolver {

    private static final int MAX_FORWARDED_ADDRESSES = 32;
    private final Set<String> trustedProxies;

    public ClientAddressResolver(@Value("${stack.security.trusted-proxies:}") String trustedProxies) {
        this.trustedProxies = Arrays.stream(trustedProxies.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toUnmodifiableSet());
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddress = normalize(request.getRemoteAddr());
        if (!trustedProxies.contains(remoteAddress)) {
            return remoteAddress;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (!StringUtils.hasText(forwarded)) {
            return remoteAddress;
        }
        String[] addresses = forwarded.split(",", MAX_FORWARDED_ADDRESSES + 1);
        if (addresses.length > MAX_FORWARDED_ADDRESSES) {
            return remoteAddress;
        }
        for (int i = addresses.length - 1; i >= 0; i--) {
            String candidate = normalize(addresses[i]);
            if (!candidate.isEmpty() && !trustedProxies.contains(candidate)) {
                return candidate;
            }
        }
        return remoteAddress;
    }

    private String normalize(String address) {
        if (!StringUtils.hasText(address)) {
            return "";
        }
        String trimmed = address.trim();
        return trimmed.length() <= 64 ? trimmed : "";
    }
}
