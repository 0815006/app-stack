package com.stack.db.migrate.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stack.common.BusinessException;
import com.stack.config.DbToolsProperties;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.ColumnInfo;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.IndexInfo;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationRequest;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationResult;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationLogItem;
import com.stack.db.migrate.dto.DbMigrateDtos.PrecheckItem;
import com.stack.db.migrate.dto.DbMigrateDtos.PrecheckResponse;
import com.stack.db.migrate.entity.DbCreatedObjectEntity;
import com.stack.db.migrate.entity.DbMigrationLogEntity;
import com.stack.db.migrate.mapper.DbCreatedObjectMapper;
import com.stack.db.migrate.mapper.DbMigrationLogMapper;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class DbMigrationService {

    private final DbConnectionService connectionService;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;
    private final DbMigrationLogMapper logMapper;
    private final DbCreatedObjectMapper createdObjectMapper;
    private final DbToolsProperties properties;
    private final Map<String, ConfirmToken> tokens = new ConcurrentHashMap<>();

    public DbMigrationService(DbConnectionService connectionService, DatabaseDialectRegistry dialectRegistry,
                              JdbcConnectionFactory connectionFactory, DbMigrationLogMapper logMapper,
                              DbCreatedObjectMapper createdObjectMapper, DbToolsProperties properties) {
        this.connectionService = connectionService;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
        this.logMapper = logMapper;
        this.createdObjectMapper = createdObjectMapper;
        this.properties = properties;
    }

    public PrecheckResponse precheck(String userId, MigrationRequest request) {
        DbConnectionConfigEntity source = connectionService.requireOwned(request.sourceConnectionId(), userId);
        DbConnectionConfigEntity target = connectionService.requireOwned(request.targetConnectionId(), userId);
        DatabaseDialect sd = dialectRegistry.get(source.getDialect());
        DatabaseDialect td = dialectRegistry.get(target.getDialect());
        if (!sd.isSameFamily(td)) {
            throw new BusinessException(44002, "跨引擎仅支持只读比对，禁止迁移");
        }
        String sourceDb = resolveDb(source, request.sourceDb());
        String targetDb = resolveDb(target, request.targetDb());
        List<String> tables = request.tables();
        if (tables == null || tables.isEmpty()) {
            throw new BusinessException(400, "请选择要迁移的表");
        }
        List<PrecheckItem> items = new ArrayList<>();
        try (Connection sc = connectionFactory.open(source, connectionService.decryptPassword(source), sourceDb);
             Connection tc = connectionFactory.open(target, connectionService.decryptPassword(target), targetDb)) {
            for (String table : tables) {
                boolean se = sd.tableExists(sc, sourceDb, table);
                boolean te = td.tableExists(tc, targetDb, table);
                if (!se) {
                    items.add(new PrecheckItem(table, "BLOCKED", "源表不存在"));
                } else if ("DATA".equalsIgnoreCase(request.mode())) {
                    if (!te) {
                        items.add(new PrecheckItem(table, "BLOCKED", "目标表不存在，无法仅迁移数据"));
                    } else {
                        long rows = count(tc, td, table);
                        items.add(rows == 0 ? new PrecheckItem(table, "INSERT_DATA", "目标表为空，可写入数据")
                                : new PrecheckItem(table, "BLOCKED", "目标表非空，仅数据迁移要求目标表为空"));
                    }
                } else {
                    items.add(new PrecheckItem(table, te ? "DROP_RECREATE" : "CREATE", te ? "目标表已存在，将先删除再重建" : "目标表不存在，将新建"));
                }
            }
        } catch (Exception exception) {
            throw new BusinessException(44001, "迁移预检失败: " + safeMessage(exception));
        }
        String token = UUID.randomUUID().toString();
        tokens.put(token, new ConfirmToken(userId, requestKey(request), LocalDateTime.now().plusSeconds(properties.getConfirmTokenSeconds())));
        return new PrecheckResponse(items, token);
    }

    public MigrationResult execute(String userId, MigrationRequest request) {
        String mode = request.mode() == null ? "STRUCTURE" : request.mode().toUpperCase(Locale.ROOT);
        if (!"DATA".equals(mode)
                && (!Boolean.TRUE.equals(request.confirmDrop()) || request.confirmToken() == null || request.confirmToken().isBlank())) {
            throw new BusinessException(44003, "结构迁移必须经过预检并显式确认");
        }
        if (!"DATA".equals(mode)) {
            ConfirmToken token = tokens.remove(request.confirmToken());
            if (token == null || !token.userId().equals(userId) || token.expiresAt().isBefore(LocalDateTime.now())
                    || !token.requestKey().equals(requestKey(request))) {
                throw new BusinessException(44003, "确认令牌无效或已过期，请重新预检");
            }
        }
        DbConnectionConfigEntity source = connectionService.requireOwned(request.sourceConnectionId(), userId);
        DbConnectionConfigEntity target = connectionService.requireOwned(request.targetConnectionId(), userId);
        DatabaseDialect sd = dialectRegistry.get(source.getDialect());
        DatabaseDialect td = dialectRegistry.get(target.getDialect());
        if (!sd.isSameFamily(td)) {
            throw new BusinessException(44002, "跨引擎仅支持只读比对，禁止迁移");
        }
        String sourceDb = resolveDb(source, request.sourceDb());
        String targetDb = resolveDb(target, request.targetDb());
        List<String> tables = request.tables() == null ? List.of() : request.tables();
        DbMigrationLogEntity log = startLog(userId, target, targetDb, mode, tables);
        long start = System.currentTimeMillis();
        List<String> dropped = new ArrayList<>();
        List<String> created = new ArrayList<>();
        List<DbCreatedObjectEntity> createdEntities = new ArrayList<>();
        long rows = 0;
        try (Connection sc = connectionFactory.open(source, connectionService.decryptPassword(source), sourceDb);
             Connection tc = connectionFactory.open(target, connectionService.decryptPassword(target), targetDb)) {
            for (String table : tables) {
                if (!sd.tableExists(sc, sourceDb, table)) {
                    throw new BusinessException(44004, "源表不存在: " + table);
                }
                if ("DATA".equals(mode)) {
                    if (!td.tableExists(tc, targetDb, table)) {
                        throw new BusinessException(44005, "目标表不存在，无法仅迁移数据: " + table);
                    }
                    if (count(tc, td, table) > 0) {
                        throw new BusinessException(44005, "目标表非空，仅数据迁移要求目标表为空: " + table);
                    }
                } else {
                    if (td.tableExists(tc, targetDb, table)) {
                        execute(tc, "DROP TABLE " + td.quote(table));
                        dropped.add(table);
                    }
                    String createSql = td.buildCreateTableSqlFromSource(sc, sd, sourceDb, table);
                    execute(tc, createSql);
                    for (IndexInfo index : td.buildIndexesFromSource(sc, sd, sourceDb, table)) {
                        execute(tc, buildIndexSql(td, table, index));
                    }
                    DbCreatedObjectEntity entity = registerCreated(userId, target, targetDb, table, log.getId());
                    createdEntities.add(entity);
                    created.add(table);
                }
                if (!"STRUCTURE".equals(mode)) {
                    rows += copyData(sc, tc, sd, td, sourceDb, targetDb, table);
                }
            }
            for (DbCreatedObjectEntity entity : createdEntities) {
                entity.setStatus("ACTIVE");
                entity.setUpdateTime(LocalDateTime.now());
                createdObjectMapper.updateById(entity);
            }
            log.setDroppedTables(truncate(String.join(",", dropped), 1000));
            finishLog(log, "SUCCESS", null, System.currentTimeMillis() - start);
            return new MigrationResult(tables.size(), dropped, created, rows, System.currentTimeMillis() - start);
        } catch (Exception exception) {
            for (DbCreatedObjectEntity entity : createdEntities) {
                entity.setStatus("ORPHAN");
                entity.setUpdateTime(LocalDateTime.now());
                createdObjectMapper.updateById(entity);
            }
            log.setDroppedTables(truncate(String.join(",", dropped), 1000));
            finishLog(log, "FAILED", safeMessage(exception), System.currentTimeMillis() - start);
            if (exception instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(44006, "迁移失败: " + safeMessage(exception));
        }
    }

    public List<MigrationLogItem> logs(String userId, int page, int size) {
        int limit = Math.min(100, Math.max(1, size));
        return logMapper.selectList(new LambdaQueryWrapper<DbMigrationLogEntity>()
                        .eq(DbMigrationLogEntity::getUserId, userId).orderByDesc(DbMigrationLogEntity::getCreateTime).last("LIMIT " + limit))
                .stream().map(log -> new MigrationLogItem(log.getId(), log.getConnectionAlias(), log.getDialect(), log.getDbName(),
                        log.getAction(), log.getMode(), log.getTableSummary(), log.getDroppedTables(), log.getStatus(),
                        log.getDurationMs(), log.getErrorMessage(), log.getCreateTime())).toList();
    }

    private long copyData(Connection sc, Connection tc, DatabaseDialect sd, DatabaseDialect td,
                          String sourceDb, String targetDb, String table) throws Exception {
        List<ColumnInfo> sourceColumns = sd.listColumns(sc, sourceDb, table);
        List<String> targetNames = td.listColumns(tc, targetDb, table).stream().map(c -> c.name().toLowerCase(Locale.ROOT)).toList();
        List<String> columns = new ArrayList<>();
        for (ColumnInfo column : sourceColumns) {
            if (targetNames.contains(column.name().toLowerCase(Locale.ROOT))) {
                columns.add(column.name());
            }
        }
        if (columns.isEmpty()) {
            throw new BusinessException(44007, "源表与目标表没有可迁移的同名列: " + table);
        }
        String select = "SELECT " + columns.stream().map(sd::quote).collect(Collectors.joining(", ")) + " FROM " + sd.quote(table);
        String insert = "INSERT INTO " + td.quote(table) + " (" + columns.stream().map(td::quote).collect(Collectors.joining(", "))
                + ") VALUES (" + columns.stream().map(c -> "?").collect(Collectors.joining(",")) + ")";
        long rows = 0;
        boolean oldAutoCommit = tc.getAutoCommit();
        tc.setAutoCommit(false);
        try (Statement statement = sc.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
             PreparedStatement ps = tc.prepareStatement(insert)) {
            statement.setFetchSize(properties.getBatchSize());
            try (ResultSet rs = statement.executeQuery(select)) {
                int batch = 0;
                while (rs.next()) {
                    for (int i = 1; i <= columns.size(); i++) {
                        ps.setObject(i, rs.getObject(i));
                    }
                    ps.addBatch();
                    batch++;
                    rows++;
                    if (batch >= properties.getBatchSize()) {
                        ps.executeBatch();
                        batch = 0;
                    }
                }
                if (batch > 0) {
                    ps.executeBatch();
                    tc.commit();
                }
            }
        } catch (Exception exception) {
            tc.rollback();
            throw exception;
        } finally {
            tc.setAutoCommit(oldAutoCommit);
        }
        return rows;
    }

    private DbCreatedObjectEntity registerCreated(String userId, DbConnectionConfigEntity target, String dbName, String table, String taskId) {
        DbCreatedObjectEntity entity = new DbCreatedObjectEntity();
        entity.setUserId(userId);
        entity.setConnectionId(target.getId());
        entity.setTaskType("MIGRATION");
        entity.setTaskId(taskId);
        entity.setDbName(dbName);
        entity.setTableName(table);
        entity.setStatus("STAGING");
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateTime(LocalDateTime.now());
        createdObjectMapper.insert(entity);
        return entity;
    }

    private DbMigrationLogEntity startLog(String userId, DbConnectionConfigEntity target, String dbName, String mode, List<String> tables) {
        DbMigrationLogEntity log = new DbMigrationLogEntity();
        log.setUserId(userId);
        log.setConnectionId(target.getId());
        log.setConnectionAlias(target.getAlias());
        log.setDialect(target.getDialect());
        log.setDbName(dbName);
        log.setAction("MIGRATE");
        log.setMode(mode);
        log.setTableSummary(truncate(String.join(",", tables), 1000));
        log.setStatus("RUNNING");
        log.setCreateTime(LocalDateTime.now());
        log.setUpdateTime(LocalDateTime.now());
        logMapper.insert(log);
        return log;
    }

    private void finishLog(DbMigrationLogEntity log, String status, String error, long duration) {
        log.setStatus(status);
        log.setErrorMessage(error == null ? null : truncate(error, 500));
        log.setDurationMs(duration);
        log.setUpdateTime(LocalDateTime.now());
        logMapper.updateById(log);
    }

    private static String buildIndexSql(DatabaseDialect dialect, String table, IndexInfo index) {
        String name = "idx_" + table + "_" + Integer.toHexString(index.name().hashCode());
        String cols = index.columns().stream().map(dialect::quote).collect(Collectors.joining(", "));
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX " + dialect.quote(name)
                + " ON " + dialect.quote(table) + " (" + cols + ")";
    }

    private static void execute(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static long count(Connection connection, DatabaseDialect dialect, String table) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + dialect.quote(table))) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String requestKey(MigrationRequest request) {
        return request.sourceConnectionId() + "|" + request.sourceDb() + "|" + request.targetConnectionId() + "|"
                + request.targetDb() + "|" + request.mode() + "|" + (request.tables() == null ? "" : String.join(",", request.tables()));
    }

    private static String resolveDb(DbConnectionConfigEntity config, String db) {
        String resolved = db == null || db.isBlank() ? config.getDbName() : db;
        if (resolved == null || resolved.isBlank()) {
            throw new BusinessException(400, "缺少数据库名");
        }
        return resolved;
    }

    private static String truncate(String value, int max) {
        return value == null ? null : value.length() > max ? value.substring(0, max) : value;
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message;
    }

    private record ConfirmToken(String userId, String requestKey, LocalDateTime expiresAt) {
    }
}
