package com.stack.controller;

import com.stack.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/system")
public class SystemController {

    @GetMapping("/info")
    public Result<SystemInfoDTO> info(HttpServletRequest request) {
        String loginIp = request.getHeader("X-Forwarded-For");
        if (loginIp == null || loginIp.isBlank()) {
            loginIp = request.getHeader("X-Real-IP");
        }
        if (loginIp == null || loginIp.isBlank()) {
            loginIp = request.getRemoteAddr();
        } else {
            loginIp = loginIp.split(",")[0].trim();
        }

        String serverTime = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        return Result.success(new SystemInfoDTO(loginIp, serverTime));
    }

    public record SystemInfoDTO(String loginIp, String serverTime) {
    }
}
