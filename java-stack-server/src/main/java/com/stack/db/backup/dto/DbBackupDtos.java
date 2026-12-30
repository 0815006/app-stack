package com.stack.db.backup.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class DbBackupDtos {

    private DbBackupDtos() {
    }

    public record SizeRequest(String connectionId, String dbName, List<String> tables, String mode) {
    }

    public record TableSize(String table, Long rows, Long bytes) {
    }

    public record SizeResponse(List<TableSize> items, String mode) {
    }

    public record ExportRequest(String connectionId, String dbName, Boolean wholeDb, List<String> tables,
                                Boolean includeStructure, Boolean includeData, Boolean includeIndexes) {
    }

    public record ExportExtraRequest(String connectionId, String dbName, List<String> objectTypes) {
    }

    public record LogItem(String id, String connectionAlias, String dialect, String dbName, String action,
                          String scope, String statType, String fileName, String objectSummary, Long rowCount,
                          Long byteSize, String status, Long durationMs, String errorMessage, LocalDateTime createTime) {
    }

    public record PageResponse<T>(List<T> items, long total, int page, int size) {
    }

    public record ImportRequest(String connectionId, String mode, String targetDbName) {
    }

    public record ImportResult(int files, int objects, long rows, long durationMs, List<String> warnings) {
    }

    public record AnalyzeTable(String table, long rows, boolean created) {
    }

    public record AnalyzeFile(String fileName, long bytes, long insertCount, long rowCount, List<AnalyzeTable> tables) {
    }

    public record AnalyzeResponse(List<AnalyzeFile> files, long totalBytes, long totalInserts, long totalRows) {
    }
}
