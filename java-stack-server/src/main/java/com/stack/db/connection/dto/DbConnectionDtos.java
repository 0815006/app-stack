package com.stack.db.connection.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class DbConnectionDtos {

    private DbConnectionDtos() {
    }

    public record ConnectionRequest(
            @NotBlank @Size(max = 64) String alias,
            @NotBlank String dialect,
            @NotBlank @Size(max = 255) String host,
            @NotNull @Min(1) @Max(65535) Integer port,
            @Size(max = 128) String dbName,
            @NotBlank @Size(max = 128) String userName,
            String passwordCipher,
            String challengeToken
    ) {
    }

    public record ConnectionResponse(
            String id,
            String alias,
            String dialect,
            String host,
            Integer port,
            String dbName,
            String userName,
            String status,
            LocalDateTime createTime,
            LocalDateTime updateTime
    ) {
    }

    public record TestResult(boolean success, String message) {
    }

    public record TableInfo(String name, String comment) {
    }
}
