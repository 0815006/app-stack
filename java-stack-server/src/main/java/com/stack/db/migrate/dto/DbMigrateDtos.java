package com.stack.db.migrate.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class DbMigrateDtos {

    private DbMigrateDtos() {
    }

    public record CompareRequest(String sourceConnectionId, String sourceDb, String targetConnectionId,
                                 String targetDb, List<String> tables) {
    }

    public record CompareResultItem(String table, String status, Boolean sourceExists, Boolean targetExists,
                                    String structureDiff, Long sourceRows, Long targetRows, String dataDiff, String skipReason) {
    }

    public record CompareResponse(String taskId, String type, List<CompareResultItem> items) {
    }

    public record CompareTaskItem(String id, String sourceDb, String targetDb, String compareType, String status,
                                  LocalDateTime createTime) {
    }

    public record MigrationRequest(String sourceConnectionId, String sourceDb, String targetConnectionId, String targetDb,
                                   List<String> tables, String mode, Boolean confirmDrop, String confirmToken) {
    }

    public record PrecheckItem(String table, String action, String message) {
    }

    public record PrecheckResponse(List<PrecheckItem> items, String confirmToken) {
    }

    public record MigrationResult(int tables, List<String> droppedTables, List<String> createdTables, long rows, long durationMs) {
    }

    public record MigrationLogItem(String id, String connectionAlias, String dialect, String dbName, String action,
                                   String mode, String tableSummary, String droppedTables, String status, Long durationMs,
                                   String errorMessage, LocalDateTime createTime) {
    }

    public record ArtifactItem(String id, String connectionId, String dbName, String tableName, String taskType,
                               String taskId, boolean existsInTarget, LocalDateTime createTime) {
    }

    public record CleanupResult(String id, String status, String message) {
    }
}
