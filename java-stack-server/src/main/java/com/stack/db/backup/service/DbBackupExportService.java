package com.stack.db.backup.service;

import com.stack.common.BusinessException;
import com.stack.db.backup.dto.DbBackupDtos.ExportExtraRequest;
import com.stack.db.backup.dto.DbBackupDtos.ExportRequest;
import com.stack.db.backup.dto.DbBackupDtos.SizeRequest;
import com.stack.db.backup.dto.DbBackupDtos.SizeResponse;
import com.stack.db.backup.dto.DbBackupDtos.TableSize;
import com.stack.db.backup.entity.DbBackupTransferLogEntity;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.ColumnInfo;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.IndexInfo;
import com.stack.db.dialect.JdbcConnectionFactory;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class DbBackupExportService {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final DbConnectionService connectionService;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;
    private final DbBackupLogService logService;

    public DbBackupExportService(DbConnectionService connectionService, DatabaseDialectRegistry dialectRegistry,
                                 JdbcConnectionFactory connectionFactory, DbBackupLogService logService) {
        this.connectionService = connectionService;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
        this.logService = logService;
    }

    public SizeResponse size(String userId, SizeRequest request) {
        DbConnectionConfigEntity config = connectionService.requireOwned(request.connectionId(), userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String dbName = resolveDb(config, request.dbName());
        boolean exact = "EXACT".equalsIgnoreCase(request.mode());
        List<TableSize> items = new ArrayList<>();
        try (Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), dbName)) {
            List<String> tables = request.tables() == null || request.tables().isEmpty()
                    ? dialect.listTables(connection, dbName) : request.tables();
            for (String table : tables) {
                Long estimatedRows = exact ? null : dialect.estimateRows(connection, dbName, table);
                long rows = estimatedRows == null ? countRows(connection, dialect, dbName, table, true) : estimatedRows;
                items.add(new TableSize(table, rows, dialect.estimateBytes(connection, dbName, table)));
            }
        } catch (Exception exception) {
            throw new BusinessException(43001, "统计表数据量失败: " + safeMessage(exception));
        }
        return new SizeResponse(items, exact ? "EXACT" : "ESTIMATE");
    }

    public List<String> extraObjects(String userId, String connectionId, String dbName, String type) {
        DbConnectionConfigEntity config = connectionService.requireOwned(connectionId, userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String resolvedDb = resolveDb(config, dbName);
        try (Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), resolvedDb)) {
            return dialect.listExtraObjects(connection, resolvedDb, type);
        } catch (Exception exception) {
            throw new BusinessException(43001, "读取附加对象失败: " + safeMessage(exception));
        }
    }

    public String exportFileName(String userId, ExportRequest request) {
        DbConnectionConfigEntity config = connectionService.requireOwned(request.connectionId(), userId);
        String dbName = resolveDb(config, request.dbName());
        boolean wholeDb = request.wholeDb() == null || request.wholeDb();
        return buildFileName(dbName, wholeDb ? "ALL" : "PART", LocalDateTime.now());
    }

    public void export(String userId, ExportRequest request, String fileName, OutputStream out) {
        DbConnectionConfigEntity config = connectionService.requireOwned(request.connectionId(), userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String dbName = resolveDb(config, request.dbName());
        boolean wholeDb = request.wholeDb() == null || request.wholeDb();
        DbBackupTransferLogEntity log = logService.start(userId, config.getId(), config.getAlias(), config.getDialect(),
                dbName, "EXPORT", wholeDb ? "DATABASE" : "TABLES", null, fileName);
        long rows = 0;
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            try (Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), dbName)) {
                List<String> tables = wholeDb || request.tables() == null || request.tables().isEmpty()
                        ? dialect.listTables(connection, dbName) : request.tables();
                writer.println("-- STACK_SQL_EXPORT v1 engine=" + config.getDialect() + " db=" + dbName);
                writer.println("-- tables=" + String.join(",", tables));
                boolean includeStructure = request.includeStructure() == null || request.includeStructure();
                boolean includeData = request.includeData() == null || request.includeData();
                boolean includeIndexes = request.includeIndexes() == null || request.includeIndexes();
                for (String table : tables) {
                    writer.println();
                    writer.println("-- table: " + table);
                    if (includeStructure) {
                        writer.println(dialect.buildCreateTableSql(connection, dbName, table) + ";");
                        if (includeIndexes) {
                            for (IndexInfo index : dialect.listIndexes(connection, dbName, table)) {
                                writer.println(buildIndexSql(dialect, table, index));
                            }
                        }
                    }
                    if (includeData) {
                        rows += exportData(connection, dialect, dbName, table, writer);
                    }
                }
                writer.flush();
                logService.finish(log, "SUCCESS", null, rows, 0);
            }
        } catch (Exception exception) {
            logService.finish(log, "FAILED", safeMessage(exception), rows, 0);
            throw new BusinessException(43002, "导出失败: " + safeMessage(exception));
        }
    }

    public String exportExtraFileName(String userId, ExportExtraRequest request) {
        DbConnectionConfigEntity config = connectionService.requireOwned(request.connectionId(), userId);
        String dbName = resolveDb(config, request.dbName());
        return buildFileName(dbName, "MORE", LocalDateTime.now());
    }

    public void exportExtra(String userId, ExportExtraRequest request, String fileName, OutputStream out) {
        DbConnectionConfigEntity config = connectionService.requireOwned(request.connectionId(), userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String dbName = resolveDb(config, request.dbName());
        DbBackupTransferLogEntity log = logService.start(userId, config.getId(), config.getAlias(), config.getDialect(),
                dbName, "EXPORT", "EXTRA", null, fileName);
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
             Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), dbName)) {
            writer.println("-- STACK_SQL_EXPORT v1 engine=" + config.getDialect() + " db=" + dbName + " scope=EXTRA");
            for (String type : request.objectTypes() == null ? List.<String>of() : request.objectTypes()) {
                for (String name : dialect.listExtraObjects(connection, dbName, type)) {
                    writer.println();
                    writer.println("-- " + type + ": " + name);
                    if ("MYSQL".equals(dialect.family().name())) {
                        writer.println(showCreate(connection, "SHOW CREATE " + type + " " + dialect.quote(name)) + ";");
                    } else {
                        List<String> definitions = objectDefinitions(connection, type, name);
                        if (definitions.isEmpty()) {
                            writer.println("-- 未读取到对象定义，请手工检查");
                        } else {
                            for (String definition : definitions) {
                                writer.println(definition.endsWith(";") ? definition : definition + ";");
                            }
                        }
                    }
                }
            }
            writer.flush();
            logService.finish(log, "SUCCESS", null, 0, 0);
        } catch (Exception exception) {
            logService.finish(log, "FAILED", safeMessage(exception), 0, 0);
            throw new BusinessException(43002, "导出附加对象失败: " + safeMessage(exception));
        }
    }

    private long exportData(Connection connection, DatabaseDialect dialect, String dbName, String table, PrintWriter writer) throws Exception {
        List<ColumnInfo> columns = dialect.listColumns(connection, dbName, table);
        List<String> quoted = new ArrayList<>();
        for (ColumnInfo column : columns) {
            quoted.add(dialect.quote(column.name()));
        }
        String prefix = "INSERT INTO " + dialect.quote(table) + " (" + String.join(", ", quoted) + ") VALUES ";
        long count = 0;
        int batch = 0;
        List<String> values = new ArrayList<>();
        try (Statement statement = connection.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            statement.setFetchSize(500);
            try (ResultSet rs = statement.executeQuery("SELECT " + String.join(", ", quoted) + " FROM " + dialect.quote(table))) {
                ResultSetMetaData meta = rs.getMetaData();
                while (rs.next()) {
                    values.add(rowLiteral(rs, meta));
                    count++;
                    batch++;
                    if (batch >= 100) {
                        writer.println(prefix + String.join(",", values) + ";");
                        values.clear();
                        batch = 0;
                    }
                }
            }
        }
        if (!values.isEmpty()) {
            writer.println(prefix + String.join(",", values) + ";");
        }
        return count;
    }

    private static String rowLiteral(ResultSet rs, ResultSetMetaData meta) throws Exception {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            if (i > 1) {
                sb.append(',');
            }
            Object value = rs.getObject(i);
            sb.append(sqlLiteral(value));
        }
        return sb.append(')').toString();
    }

    public static String sqlLiteral(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof Number) {
            return value.toString();
        }
        if (value instanceof byte[] bytes) {
            StringBuilder hex = new StringBuilder("X'");
            for (byte b : bytes) {
                hex.append(String.format("%02X", b));
            }
            return hex.append('\'').toString();
        }
        String text = value.toString().replace("\\", "\\\\").replace("'", "''");
        return "'" + text + "'";
    }

    private static String buildIndexSql(DatabaseDialect dialect, String table, IndexInfo index) {
        List<String> cols = new ArrayList<>();
        for (String column : index.columns()) {
            cols.add(dialect.quote(column));
        }
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX " + dialect.quote(index.name())
                + " ON " + dialect.quote(table) + " (" + String.join(", ", cols) + ");";
    }

    private static String showCreate(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            if (rs.next()) {
                for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                    String value = rs.getString(i);
                    if (value != null && value.toUpperCase(Locale.ROOT).startsWith("CREATE")) {
                        return value;
                    }
                }
            }
        }
        return "-- 无法读取对象定义";
    }

    private static List<String> objectDefinitions(Connection connection, String type, String name) throws Exception {
        String sql = switch (type.toUpperCase(Locale.ROOT)) {
            case "VIEW" -> "SELECT 'CREATE OR REPLACE VIEW ' || quote_ident(n.nspname) || '.' || quote_ident(c.relname) "
                    + "|| ' AS ' || pg_get_viewdef(c.oid, true) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace "
                    + "WHERE n.nspname = 'public' AND c.relname = ?";
            case "PROCEDURE", "FUNCTION" -> "SELECT pg_get_functiondef(p.oid) FROM pg_proc p "
                    + "JOIN pg_namespace n ON n.oid = p.pronamespace WHERE n.nspname = 'public' AND p.proname = ?";
            case "TRIGGER" -> "SELECT pg_get_triggerdef(t.oid) FROM pg_trigger t "
                    + "JOIN pg_class c ON c.oid = t.tgrelid JOIN pg_namespace n ON n.oid = c.relnamespace "
                    + "WHERE n.nspname = 'public' AND t.tgname = ? AND NOT t.tgisinternal";
            default -> "";
        };
        if (sql.isBlank()) {
            return List.of();
        }
        List<String> definitions = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String definition = rs.getString(1);
                    if (definition != null && !definition.isBlank()) {
                        definitions.add(definition);
                    }
                }
            }
        }
        return definitions;
    }

    private long countRows(Connection connection, DatabaseDialect dialect, String dbName, String table, boolean exact) throws Exception {
        try (Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + dialect.quote(table))) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static String resolveDb(DbConnectionConfigEntity config, String dbName) {
        String resolved = dbName == null || dbName.isBlank() ? config.getDbName() : dbName;
        if (resolved == null || resolved.isBlank()) {
            throw new BusinessException(400, "缺少数据库名");
        }
        return resolved;
    }

    static String buildFileName(String dbName, String scope, LocalDateTime time) {
        return dbName + "_" + scope + "_" + time.format(FILE_TIME) + ".sql";
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message.substring(0, Math.min(300, message.length()));
    }
}
