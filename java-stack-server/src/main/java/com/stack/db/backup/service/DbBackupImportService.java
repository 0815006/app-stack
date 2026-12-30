package com.stack.db.backup.service;

import com.stack.common.BusinessException;
import com.stack.config.DbToolsProperties;
import com.stack.db.backup.SqlScriptSplitter;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeFile;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeResponse;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeTable;
import com.stack.db.backup.dto.DbBackupDtos.ImportResult;
import com.stack.db.backup.entity.DbBackupTransferLogEntity;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.migrate.entity.DbCreatedObjectEntity;
import com.stack.db.migrate.mapper.DbCreatedObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DbBackupImportService {

    private static final Pattern CREATE_TABLE = Pattern.compile("(?is)CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?[`\"]?([A-Za-z0-9_$]+)[`\"]?");
    private static final Pattern INSERT_TABLE = Pattern.compile("(?is)^INSERT\\s+INTO\\s+[`\"]?([A-Za-z0-9_$]+)[`\"]?");

    private final DbConnectionService connectionService;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;
    private final DbBackupLogService logService;
    private final DbCreatedObjectMapper createdObjectMapper;
    private final DbToolsProperties properties;

    public DbBackupImportService(DbConnectionService connectionService, DatabaseDialectRegistry dialectRegistry,
                                 JdbcConnectionFactory connectionFactory, DbBackupLogService logService,
                                 DbCreatedObjectMapper createdObjectMapper, DbToolsProperties properties) {
        this.connectionService = connectionService;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
        this.logService = logService;
        this.createdObjectMapper = createdObjectMapper;
        this.properties = properties;
    }

    public AnalyzeResponse analyze(List<MultipartFile> files) {
        List<AnalyzeFile> items = new ArrayList<>();
        long totalBytes = 0;
        long totalInserts = 0;
        long totalRows = 0;
        for (MultipartFile file : files) {
            validateFile(file);
            long inserts = 0;
            long fileRows = 0;
            Map<String, TableAnalysis> tables = new LinkedHashMap<>();
            try (InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
                long[] counter = {0};
                SqlScriptSplitter.read(reader, statement -> {
                    String normalized = statement.trim().toUpperCase(Locale.ROOT);
                    if (normalized.startsWith("INSERT")) {
                        counter[0]++;
                        Matcher matcher = INSERT_TABLE.matcher(statement.trim());
                        if (matcher.find()) {
                            long rows = countInsertRows(statement);
                            TableAnalysis table = tables.computeIfAbsent(matcher.group(1), ignored -> new TableAnalysis());
                            table.rows += rows;
                        }
                    }
                    Matcher create = CREATE_TABLE.matcher(statement);
                    if (create.find()) {
                        tables.computeIfAbsent(create.group(1), ignored -> new TableAnalysis()).created = true;
                    }
                });
                inserts = counter[0];
            } catch (Exception exception) {
                throw new BusinessException(43010, "分析文件失败: " + file.getOriginalFilename() + ": " + safeMessage(exception));
            }
            List<AnalyzeTable> tableItems = new ArrayList<>();
            for (Map.Entry<String, TableAnalysis> entry : tables.entrySet()) {
                tableItems.add(new AnalyzeTable(entry.getKey(), entry.getValue().rows, entry.getValue().created));
                fileRows += entry.getValue().rows;
            }
            items.add(new AnalyzeFile(file.getOriginalFilename(), file.getSize(), inserts, fileRows, tableItems));
            totalBytes += file.getSize();
            totalInserts += inserts;
            totalRows += fileRows;
        }
        return new AnalyzeResponse(items, totalBytes, totalInserts, totalRows);
    }

    static long countInsertRows(String statement) {
        int valuesIndex = findKeywordOutsideQuotes(statement, "VALUES");
        if (valuesIndex < 0) {
            return 1;
        }
        long rows = 0;
        int depth = 0;
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inBacktick = false;
        for (int i = valuesIndex + "VALUES".length(); i < statement.length(); i++) {
            char c = statement.charAt(i);
            if (inSingle) {
                if (c == '\\') {
                    i++;
                } else if (c == '\'') {
                    if (i + 1 < statement.length() && statement.charAt(i + 1) == '\'') {
                        i++;
                    } else {
                        inSingle = false;
                    }
                }
                continue;
            }
            if (inDouble) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    if (i + 1 < statement.length() && statement.charAt(i + 1) == '"') {
                        i++;
                    } else {
                        inDouble = false;
                    }
                }
                continue;
            }
            if (inBacktick) {
                if (c == '`') {
                    inBacktick = false;
                }
                continue;
            }
            if (c == '\'') {
                inSingle = true;
            } else if (c == '"') {
                inDouble = true;
            } else if (c == '`') {
                inBacktick = true;
            } else if (c == '(') {
                if (depth == 0) {
                    rows++;
                }
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            }
        }
        return rows > 0 ? rows : 1;
    }

    private static int findKeywordOutsideQuotes(String sql, String keyword) {
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inBacktick = false;
        for (int i = 0; i <= sql.length() - keyword.length(); i++) {
            char c = sql.charAt(i);
            if (inSingle) {
                if (c == '\\') {
                    i++;
                } else if (c == '\'') {
                    if (i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                        i++;
                    } else {
                        inSingle = false;
                    }
                }
                continue;
            }
            if (inDouble) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    if (i + 1 < sql.length() && sql.charAt(i + 1) == '"') {
                        i++;
                    } else {
                        inDouble = false;
                    }
                }
                continue;
            }
            if (inBacktick) {
                if (c == '`') {
                    inBacktick = false;
                }
                continue;
            }
            if (c == '\'') {
                inSingle = true;
            } else if (c == '"') {
                inDouble = true;
            } else if (c == '`') {
                inBacktick = true;
            } else if (sql.regionMatches(true, i, keyword, 0, keyword.length())
                    && (i == 0 || !isIdentifierPart(sql.charAt(i - 1)))
                    && (i + keyword.length() == sql.length() || !isIdentifierPart(sql.charAt(i + keyword.length())))) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isIdentifierPart(char value) {
        return Character.isLetterOrDigit(value) || value == '_' || value == '$';
    }

    private static final class TableAnalysis {
        private long rows;
        private boolean created;
    }

    public ImportResult importFiles(String userId, String connectionId, String mode, String targetDbName,
                                    List<MultipartFile> files) {
        DbConnectionConfigEntity config = connectionService.requireOwned(connectionId, userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String dbName = targetDbName == null || targetDbName.isBlank() ? config.getDbName() : targetDbName.trim();
        if (dbName == null || dbName.isBlank()) {
            throw new BusinessException(400, "缺少目标数据库名");
        }
        if (!dbName.matches("[A-Za-z0-9_$]+")) {
            throw new BusinessException(400, "目标数据库名不合法");
        }
        if (files == null || files.isEmpty()) {
            throw new BusinessException(400, "请选择 .sql 文件");
        }
        String firstFileName = files.get(0).getOriginalFilename();
        DbBackupTransferLogEntity log = logService.start(userId, config.getId(), config.getAlias(), config.getDialect(),
                dbName, "IMPORT", "TABLES", null, firstFileName);
        long start = System.currentTimeMillis();
        long rows = 0;
        List<DbCreatedObjectEntity> created = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                validateFile(file);
            }
            String password = connectionService.decryptPassword(config);
            if ("NEW_DATABASE".equalsIgnoreCase(mode)) {
                try (Connection serverConnection = connectionFactory.open(config.getDialect(), config.getHost(), config.getPort(),
                        "", config.getUserName(), password); Statement statement = serverConnection.createStatement()) {
                    statement.executeUpdate("CREATE DATABASE IF NOT EXISTS " + dialect.quote(dbName));
                }
            }
            try (Connection connection = connectionFactory.open(config.getDialect(), config.getHost(), config.getPort(),
                    dbName, config.getUserName(), password)) {
                for (MultipartFile file : files) {
                    scanDangerous(file);
                }
                for (MultipartFile file : files) {
                    rows += executeFile(userId, config, dialect, connection, dbName, file, created);
                }
            }
            for (DbCreatedObjectEntity entity : created) {
                entity.setStatus("ACTIVE");
                entity.setUpdateTime(LocalDateTime.now());
                createdObjectMapper.updateById(entity);
            }
            logService.finish(log, "SUCCESS", null, rows, totalBytes(files));
            return new ImportResult(files.size(), created.size(), rows, System.currentTimeMillis() - start, List.of());
        } catch (Exception exception) {
            for (DbCreatedObjectEntity entity : created) {
                entity.setStatus("ORPHAN");
                entity.setUpdateTime(LocalDateTime.now());
                createdObjectMapper.updateById(entity);
            }
            logService.finish(log, "FAILED", safeMessage(exception), rows, totalBytes(files));
            throw new BusinessException(43011, "导入失败: " + safeMessage(exception));
        }
    }

    private long executeFile(String userId, DbConnectionConfigEntity config, DatabaseDialect dialect, Connection connection,
                             String dbName, MultipartFile file, List<DbCreatedObjectEntity> created) throws Exception {
        long[] rows = {0};
        String taskId = String.valueOf(System.currentTimeMillis());
        try (InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            SqlScriptSplitter.read(reader, statement -> {
                String trimmed = statement.trim();
                String upper = trimmed.replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
                if (upper.startsWith("SET ") || upper.startsWith("USE ") || upper.startsWith("LOCK ") || upper.startsWith("UNLOCK ")) {
                    return;
                }
                Matcher create = CREATE_TABLE.matcher(trimmed);
                if (create.find()) {
                    String table = create.group(1);
                    if (dialect.tableExists(connection, dbName, table)) {
                        throw new BusinessException(43012, "目标表已存在: " + table);
                    }
                    try (Statement statementExecutor = connection.createStatement()) {
                        statementExecutor.execute(trimmed);
                    }
                    DbCreatedObjectEntity entity = new DbCreatedObjectEntity();
                    entity.setUserId(userId);
                    entity.setConnectionId(config.getId());
                    entity.setTaskType("IMPORT");
                    entity.setTaskId(taskId);
                    entity.setDbName(dbName);
                    entity.setTableName(table);
                    entity.setStatus("STAGING");
                    entity.setCreateTime(LocalDateTime.now());
                    entity.setUpdateTime(LocalDateTime.now());
                    createdObjectMapper.insert(entity);
                    created.add(entity);
                    return;
                }
                try (Statement statementExecutor = connection.createStatement()) {
                    statementExecutor.execute(trimmed);
                }
                if (upper.startsWith("INSERT")) {
                    rows[0]++;
                }
            });
        }
        return rows[0];
    }

    private void scanDangerous(MultipartFile file) {
        try (InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            SqlScriptSplitter.read(reader, statement -> {
                String reason = SqlScriptSplitter.dangerousReason(statement);
                if (reason != null) {
                    throw new BusinessException(43013, "导入文件不合法: " + reason);
                }
            });
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(43013, "扫描导入文件失败: " + safeMessage(exception));
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "导入文件不能为空");
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".sql")) {
            throw new BusinessException(400, "仅支持 .sql 文件");
        }
        if (file.getSize() > properties.getMaxImportBytes()) {
            throw new BusinessException(400, "导入文件超过大小上限");
        }
    }

    private static long totalBytes(List<MultipartFile> files) {
        long total = 0;
        for (MultipartFile file : files) {
            total += file.getSize();
        }
        return total;
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message.substring(0, Math.min(300, message.length()));
    }
}
