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
import com.stack.db.migrate.dto.DbMigrateDtos.CompareRequest;
import com.stack.db.migrate.dto.DbMigrateDtos.CompareResponse;
import com.stack.db.migrate.dto.DbMigrateDtos.CompareResultItem;
import com.stack.db.migrate.entity.DbCompareResultEntity;
import com.stack.db.migrate.entity.DbCompareTaskEntity;
import com.stack.db.migrate.mapper.DbCompareResultMapper;
import com.stack.db.migrate.mapper.DbCompareTaskMapper;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DbCompareService {

    private final DbConnectionService connectionService;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;
    private final DbCompareTaskMapper taskMapper;
    private final DbCompareResultMapper resultMapper;
    private final DbToolsProperties properties;

    public DbCompareService(DbConnectionService connectionService, DatabaseDialectRegistry dialectRegistry,
                            JdbcConnectionFactory connectionFactory, DbCompareTaskMapper taskMapper,
                            DbCompareResultMapper resultMapper, DbToolsProperties properties) {
        this.connectionService = connectionService;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
        this.taskMapper = taskMapper;
        this.resultMapper = resultMapper;
        this.properties = properties;
    }

    public CompareResponse structureCompare(String userId, CompareRequest request) {
        return compare(userId, request, "STRUCTURE");
    }

    public CompareResponse rowCountCompare(String userId, CompareRequest request) {
        return compare(userId, request, "ROW_COUNT");
    }

    public CompareResponse fullDataCompare(String userId, CompareRequest request) {
        return compare(userId, request, "FULL_DATA");
    }

    public List<com.stack.db.migrate.dto.DbMigrateDtos.CompareTaskItem> tasks(String userId, int page, int size) {
        int limit = Math.min(100, Math.max(1, size));
        List<DbCompareTaskEntity> list = taskMapper.selectList(new LambdaQueryWrapper<DbCompareTaskEntity>()
                .eq(DbCompareTaskEntity::getUserId, userId).orderByDesc(DbCompareTaskEntity::getCreateTime)
                .last("LIMIT " + limit));
        return list.stream().map(t -> new com.stack.db.migrate.dto.DbMigrateDtos.CompareTaskItem(t.getId(), t.getSourceDb(),
                t.getTargetDb(), t.getCompareType(), t.getStatus(), t.getCreateTime())).toList();
    }

    private CompareResponse compare(String userId, CompareRequest request, String type) {
        DbConnectionConfigEntity source = connectionService.requireOwned(request.sourceConnectionId(), userId);
        DbConnectionConfigEntity target = connectionService.requireOwned(request.targetConnectionId(), userId);
        DatabaseDialect sourceDialect = dialectRegistry.get(source.getDialect());
        DatabaseDialect targetDialect = dialectRegistry.get(target.getDialect());
        String sourceDb = resolveDb(source, request.sourceDb());
        String targetDb = resolveDb(target, request.targetDb());
        DbCompareTaskEntity task = new DbCompareTaskEntity();
        task.setUserId(userId);
        task.setSourceConnectionId(source.getId());
        task.setSourceDb(sourceDb);
        task.setTargetConnectionId(target.getId());
        task.setTargetDb(targetDb);
        task.setCompareType(type);
        task.setStatus("RUNNING");
        task.setCreateTime(LocalDateTime.now());
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.insert(task);
        List<CompareResultItem> items = new ArrayList<>();
        try (Connection sourceConnection = connectionFactory.open(source, connectionService.decryptPassword(source), sourceDb);
             Connection targetConnection = connectionFactory.open(target, connectionService.decryptPassword(target), targetDb)) {
            List<String> tables = resolveTables(request.tables(), sourceDialect, targetDialect, sourceConnection, targetConnection, sourceDb, targetDb);
            task.setTableSummary(truncate(String.join(",", tables), 500));
            for (String table : tables) {
                CompareResultItem item = switch (type) {
                    case "STRUCTURE" -> compareStructure(sourceConnection, targetConnection, sourceDialect, targetDialect, sourceDb, targetDb, table);
                    case "ROW_COUNT" -> compareRowCount(sourceConnection, targetConnection, sourceDialect, targetDialect, sourceDb, targetDb, table);
                    default -> compareFullData(sourceConnection, targetConnection, sourceDialect, targetDialect, sourceDb, targetDb, table);
                };
                items.add(item);
                saveResult(task.getId(), item);
            }
            task.setStatus("SUCCESS");
            task.setUpdateTime(LocalDateTime.now());
            taskMapper.updateById(task);
            return new CompareResponse(task.getId(), type, items);
        } catch (BusinessException exception) {
            task.setStatus("FAILED");
            task.setErrorMessage(truncate(exception.getMessage(), 500));
            taskMapper.updateById(task);
            throw exception;
        } catch (Exception exception) {
            task.setStatus("FAILED");
            task.setErrorMessage(truncate(safeMessage(exception), 500));
            taskMapper.updateById(task);
            throw new BusinessException(44001, "比对失败: " + safeMessage(exception));
        }
    }

    private CompareResultItem compareStructure(Connection sc, Connection tc, DatabaseDialect sd, DatabaseDialect td,
                                               String sdb, String tdb, String table) throws Exception {
        boolean se = sd.tableExists(sc, sdb, table);
        boolean te = td.tableExists(tc, tdb, table);
        if (!se && !te) {
            return new CompareResultItem(table, "ERROR", false, false, null, null, null, null, "两侧均不存在该表");
        }
        if (!se || !te) {
            return new CompareResultItem(table, "DIFFERENT", se, te, "表仅存在于" + (se ? "源库" : "目标库"), null, null, null, null);
        }
        Map<String, String> sourceCols = columns(sc, sd, sdb, table);
        Map<String, String> targetCols = columns(tc, td, tdb, table);
        List<String> diffs = new ArrayList<>();
        for (String col : sourceCols.keySet()) {
            if (!targetCols.containsKey(col)) {
                diffs.add("目标缺少列 " + col);
            } else if (!sourceCols.get(col).equals(targetCols.get(col))) {
                diffs.add("列 " + col + " 类型不同: " + sourceCols.get(col) + " vs " + targetCols.get(col));
            }
        }
        for (String col : targetCols.keySet()) {
            if (!sourceCols.containsKey(col)) {
                diffs.add("目标多出列 " + col);
            }
        }
        String sourceIdx = indexSignature(sd.listIndexes(sc, sdb, table));
        String targetIdx = indexSignature(td.listIndexes(tc, tdb, table));
        if (!sourceIdx.equals(targetIdx)) {
            diffs.add("索引不一致");
        }
        String sourcePk = String.join(",", sd.listPrimaryKeys(sc, sdb, table));
        String targetPk = String.join(",", td.listPrimaryKeys(tc, tdb, table));
        if (!sourcePk.equals(targetPk)) {
            diffs.add("主键不一致: " + sourcePk + " vs " + targetPk);
        }
        String diff = diffs.isEmpty() ? null : truncate(String.join("; ", diffs), 1000);
        return new CompareResultItem(table, diffs.isEmpty() ? "SAME" : "DIFFERENT", true, true, diff, null, null, null, null);
    }

    private CompareResultItem compareRowCount(Connection sc, Connection tc, DatabaseDialect sd, DatabaseDialect td,
                                              String sdb, String tdb, String table) throws Exception {
        boolean se = sd.tableExists(sc, sdb, table);
        boolean te = td.tableExists(tc, tdb, table);
        Long sr = se ? count(sc, sd, table) : null;
        Long tr = te ? count(tc, td, table) : null;
        String status = se && te && sr.equals(tr) ? "SAME" : "DIFFERENT";
        String reason = !se || !te ? "表仅存在于" + (se ? "源库" : "目标库") : null;
        return new CompareResultItem(table, reason == null ? status : "DIFFERENT", se, te, null, sr, tr, null, reason);
    }

    private CompareResultItem compareFullData(Connection sc, Connection tc, DatabaseDialect sd, DatabaseDialect td,
                                              String sdb, String tdb, String table) throws Exception {
        boolean se = sd.tableExists(sc, sdb, table);
        boolean te = td.tableExists(tc, tdb, table);
        if (!se || !te) {
            return new CompareResultItem(table, "DIFFERENT", se, te, null, null, null, null, "表仅存在于" + (se ? "源库" : "目标库"));
        }
        List<String> sourceKey = resolveDataKey(sc, sd, sdb, table);
        List<String> targetKey = resolveDataKey(tc, td, tdb, table);
        if (sourceKey.isEmpty() || targetKey.isEmpty()) {
            return new CompareResultItem(table, "UNSUPPORTED", true, true, null, null, null, null, "无主键或非空唯一键的表不支持完整数据比对");
        }
        if (!String.join(",", sourceKey).equalsIgnoreCase(String.join(",", targetKey))) {
            return new CompareResultItem(table, "DIFFERENT", true, true, null, null, null, null, "主键或唯一键不一致，无法对齐比对");
        }
        List<String> sourceCols = sd.listColumns(sc, sdb, table).stream().map(ColumnInfo::name).toList();
        List<String> targetCols = td.listColumns(tc, tdb, table).stream().map(ColumnInfo::name).toList();
        if (!sourceCols.stream().map(String::toLowerCase).collect(Collectors.toSet())
                .equals(targetCols.stream().map(String::toLowerCase).collect(Collectors.toSet()))) {
            return new CompareResultItem(table, "DIFFERENT", true, true, "列集合不一致", null, null, null, "列集合不一致，跳过完整数据比对");
        }
        Map<String, String> targetByName = targetCols.stream()
                .collect(Collectors.toMap(name -> name.toLowerCase(), name -> name));
        List<String> sourceOrdered = new ArrayList<>(sourceKey);
        sourceCols.stream().filter(name -> !sourceKey.contains(name)).forEach(sourceOrdered::add);
        List<String> targetOrdered = sourceOrdered.stream().map(name -> targetByName.get(name.toLowerCase())).toList();
        String orderBy = sourceKey.stream().map(sd::quote).collect(Collectors.joining(", "));
        String colsSql = sourceOrdered.stream().map(sd::quote).collect(Collectors.joining(", "));
        String targetOrder = targetKey.stream().map(td::quote).collect(Collectors.joining(", "));
        String targetColsSql = targetOrdered.stream().map(td::quote).collect(Collectors.joining(", "));
        long sourceRows = 0;
        long targetRows = 0;
        List<String> diffs = new ArrayList<>();
        try (Statement s1 = sc.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
             Statement s2 = tc.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            s1.setFetchSize(500);
            s2.setFetchSize(500);
            try (ResultSet r1 = s1.executeQuery("SELECT " + colsSql + " FROM " + sd.quote(table) + " ORDER BY " + orderBy);
                 ResultSet r2 = s2.executeQuery("SELECT " + targetColsSql + " FROM " + td.quote(table) + " ORDER BY " + targetOrder)) {
                int pkCount = sourceKey.size();
                boolean has1 = r1.next();
                boolean has2 = r2.next();
                while (has1 || has2) {
                    String key1 = has1 ? key(r1, pkCount) : null;
                    String key2 = has2 ? key(r2, pkCount) : null;
                    if (key1 == null) {
                        targetRows++;
                        if (diffs.size() < properties.getSampleLimit()) diffs.add("目标多出主键 " + key2);
                        has2 = r2.next();
                    } else if (key2 == null) {
                        sourceRows++;
                        if (diffs.size() < properties.getSampleLimit()) diffs.add("目标缺少主键 " + key1);
                        has1 = r1.next();
                    } else {
                        int cmp = compareKeys(r1, r2, pkCount);
                        if (cmp < 0) {
                            sourceRows++;
                            if (diffs.size() < properties.getSampleLimit()) diffs.add("目标缺少主键 " + key1);
                            has1 = r1.next();
                        } else if (cmp > 0) {
                            targetRows++;
                            if (diffs.size() < properties.getSampleLimit()) diffs.add("目标多出主键 " + key2);
                            has2 = r2.next();
                        } else {
                            sourceRows++;
                            targetRows++;
                            if (!rowHash(r1, sourceOrdered.size()).equals(rowHash(r2, targetOrdered.size())) && diffs.size() < properties.getSampleLimit()) {
                                diffs.add("主键 " + key1 + " 行内容不同");
                            }
                            has1 = r1.next();
                            has2 = r2.next();
                        }
                    }
                }
            }
        }
        String status = diffs.isEmpty() && sourceRows == targetRows ? "SAME" : "DIFFERENT";
        return new CompareResultItem(table, status, true, true, null, sourceRows, targetRows,
                diffs.isEmpty() ? null : truncate(String.join("; ", diffs), 1000), null);
    }

    private static String key(ResultSet rs, int pkCount) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= pkCount; i++) {
            Object value = rs.getObject(i);
            sb.append(value == null ? "" : value.toString()).append('\u0001');
        }
        return sb.toString();
    }

    private static int compareKeys(ResultSet left, ResultSet right, int pkCount) throws Exception {
        for (int i = 1; i <= pkCount; i++) {
            Object leftValue = left.getObject(i);
            Object rightValue = right.getObject(i);
            int compared;
            if (leftValue instanceof Number leftNumber && rightValue instanceof Number rightNumber) {
                compared = new BigDecimal(leftNumber.toString()).compareTo(new BigDecimal(rightNumber.toString()));
            } else {
                compared = String.valueOf(leftValue).compareTo(String.valueOf(rightValue));
            }
            if (compared != 0) {
                return compared;
            }
        }
        return 0;
    }

    private static String rowHash(ResultSet rs, int count) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            Object value = rs.getObject(i);
            sb.append(value == null ? "\u0000" : value.toString()).append('\u0001');
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static List<String> resolveDataKey(Connection connection, DatabaseDialect dialect,
                                               String database, String table) throws Exception {
        List<String> primaryKeys = dialect.listPrimaryKeys(connection, database, table);
        if (!primaryKeys.isEmpty()) {
            return primaryKeys;
        }
        Set<String> nullableColumns = dialect.listColumns(connection, database, table).stream()
                .filter(ColumnInfo::nullable)
                .map(column -> column.name().toLowerCase())
                .collect(Collectors.toSet());
        for (IndexInfo index : dialect.listIndexes(connection, database, table)) {
            boolean nonNull = index.columns().stream().allMatch(column -> !nullableColumns.contains(column.toLowerCase()));
            if (index.unique() && nonNull) {
                return index.columns();
            }
        }
        return List.of();
    }

    private void saveResult(String taskId, CompareResultItem item) {
        DbCompareResultEntity entity = new DbCompareResultEntity();
        entity.setTaskId(taskId);
        entity.setTableName(item.table());
        entity.setStatus(item.status());
        entity.setSourceExists(item.sourceExists());
        entity.setTargetExists(item.targetExists());
        entity.setStructureDiff(item.structureDiff());
        entity.setSourceRows(item.sourceRows());
        entity.setTargetRows(item.targetRows());
        entity.setDataDiff(item.dataDiff());
        entity.setSkipReason(item.skipReason());
        entity.setCreateTime(LocalDateTime.now());
        resultMapper.insert(entity);
    }

    private static Map<String, String> columns(Connection connection, DatabaseDialect dialect, String db, String table) throws Exception {
        Map<String, String> map = new LinkedHashMap<>();
        for (ColumnInfo column : dialect.listColumns(connection, db, table)) {
            map.put(column.name().toLowerCase(), column.signature());
        }
        return map;
    }

    private static String indexSignature(List<IndexInfo> indexes) {
        return indexes.stream().map(i -> (i.unique() ? "U:" : "N:") + String.join(",", i.columns())).sorted().collect(Collectors.joining("|"));
    }

    private static long count(Connection connection, DatabaseDialect dialect, String table) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + dialect.quote(table))) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static List<String> resolveTables(List<String> requested, DatabaseDialect sd, DatabaseDialect td,
                                              Connection sc, Connection tc, String sdb, String tdb) throws Exception {
        if (requested != null && !requested.isEmpty()) {
            return requested;
        }
        Set<String> set = new LinkedHashSet<>(sd.listTables(sc, sdb));
        set.addAll(td.listTables(tc, tdb));
        return new ArrayList<>(set);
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
}
