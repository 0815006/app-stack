package com.stack.db.dialect;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 基于 JDBC 元数据的通用方言实现。
 */
public abstract class AbstractJdbcDialect implements DatabaseDialect {

    protected static final Set<String> RESERVED = Set.of("table", "order", "group", "user", "key", "index", "select", "from", "where");

    @Override
    public boolean isSameFamily(DatabaseDialect other) {
        return other != null && family() == other.family();
    }

    @Override
    public String quote(String identifier) {
        if (identifier == null || !identifier.matches("[A-Za-z0-9_$]+")) {
            throw new IllegalArgumentException("非法标识符: " + identifier);
        }
        return "`" + identifier + "`";
    }

    protected String quoteDouble(String identifier) {
        if (identifier == null || !identifier.matches("[A-Za-z0-9_$]+")) {
            throw new IllegalArgumentException("非法标识符: " + identifier);
        }
        return "\"" + identifier + "\"";
    }

    @Override
    public boolean tableExists(Connection connection, String database, String table) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getTables(catalog(connection, database), schema(connection, database), table, new String[]{"TABLE"})) {
            while (rs.next()) {
                if (table.equalsIgnoreCase(rs.getString("TABLE_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }

    protected String catalog(Connection connection, String database) {
        return database;
    }

    protected String schema(Connection connection, String database) {
        return null;
    }

    @Override
    public List<String> listTables(Connection connection, String database) throws SQLException {
        List<String> tables = new ArrayList<>();
        try (ResultSet rs = connection.getMetaData().getTables(catalog(connection, database), schema(connection, database), "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                tables.add(rs.getString("TABLE_NAME"));
            }
        }
        return tables;
    }

    @Override
    public Map<String, String> listTableComments(Connection connection, String database) throws SQLException {
        Map<String, String> comments = new LinkedHashMap<>();
        try (ResultSet rs = connection.getMetaData().getTables(catalog(connection, database), schema(connection, database), "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                String comment = rs.getString("REMARKS");
                comments.put(name, comment == null ? "" : comment.trim());
            }
        }
        return comments;
    }

    @Override
    public List<ColumnInfo> listColumns(Connection connection, String database, String table) throws SQLException {
        Set<String> primaryKeys = new LinkedHashSet<>(listPrimaryKeys(connection, database, table));
        List<ColumnInfo> columns = new ArrayList<>();
        try (ResultSet rs = connection.getMetaData().getColumns(catalog(connection, database), schema(connection, database), table, null)) {
            while (rs.next()) {
                String name = rs.getString("COLUMN_NAME");
                columns.add(new ColumnInfo(
                        name,
                        rs.getString("TYPE_NAME"),
                        rs.getInt("COLUMN_SIZE"),
                        rs.getInt("DECIMAL_DIGITS"),
                        "YES".equalsIgnoreCase(rs.getString("IS_NULLABLE")),
                        rs.getString("COLUMN_DEF"),
                        "YES".equalsIgnoreCase(rs.getString("IS_AUTOINCREMENT")),
                        rs.getString("REMARKS"),
                        primaryKeys.contains(name)));
            }
        }
        return columns;
    }

    @Override
    public List<String> listPrimaryKeys(Connection connection, String database, String table) throws SQLException {
        List<String> keys = new ArrayList<>();
        Map<Integer, String> ordered = new LinkedHashMap<>();
        try (ResultSet rs = connection.getMetaData().getPrimaryKeys(catalog(connection, database), schema(connection, database), table)) {
            while (rs.next()) {
                ordered.put(rs.getInt("KEY_SEQ"), rs.getString("COLUMN_NAME"));
            }
        }
        ordered.keySet().stream().sorted().forEach(key -> keys.add(ordered.get(key)));
        return keys;
    }

    @Override
    public List<IndexInfo> listIndexes(Connection connection, String database, String table) throws SQLException {
        Map<String, Map<Integer, String>> grouped = new LinkedHashMap<>();
        Map<String, Boolean> unique = new LinkedHashMap<>();
        try (ResultSet rs = connection.getMetaData().getIndexInfo(catalog(connection, database), schema(connection, database), table, false, false)) {
            while (rs.next()) {
                String name = rs.getString("INDEX_NAME");
                String column = rs.getString("COLUMN_NAME");
                if (name == null || column == null || name.equalsIgnoreCase("PRIMARY")) {
                    continue;
                }
                grouped.computeIfAbsent(name, key -> new LinkedHashMap<>()).put(rs.getInt("ORDINAL_POSITION"), column);
                unique.put(name, !rs.getBoolean("NON_UNIQUE"));
            }
        }
        List<IndexInfo> indexes = new ArrayList<>();
        for (Map.Entry<String, Map<Integer, String>> entry : grouped.entrySet()) {
            List<String> cols = new ArrayList<>();
            entry.getValue().keySet().stream().sorted().forEach(pos -> cols.add(entry.getValue().get(pos)));
            indexes.add(new IndexInfo(entry.getKey(), Boolean.TRUE.equals(unique.get(entry.getKey())), cols));
        }
        return indexes;
    }

    @Override
    public String buildCreateTableSql(Connection connection, String database, String table) throws SQLException {
        List<ColumnInfo> columns = listColumns(connection, database, table);
        List<String> primaryKeys = listPrimaryKeys(connection, database, table);
        return buildCreateTableSql(columns, primaryKeys, table);
    }

    @Override
    public String buildCreateTableSqlFromSource(Connection sourceConnection, DatabaseDialect sourceDialect,
                                                String sourceDatabase, String table) throws SQLException {
        List<ColumnInfo> columns = sourceDialect.listColumns(sourceConnection, sourceDatabase, table);
        List<String> primaryKeys = sourceDialect.listPrimaryKeys(sourceConnection, sourceDatabase, table);
        return buildCreateTableSql(columns, primaryKeys, table);
    }

    @Override
    public List<IndexInfo> buildIndexesFromSource(Connection sourceConnection, DatabaseDialect sourceDialect,
                                                  String sourceDatabase, String table) throws SQLException {
        return sourceDialect.listIndexes(sourceConnection, sourceDatabase, table);
    }

    private String buildCreateTableSql(List<ColumnInfo> columns, List<String> primaryKeys, String table) {
        StringBuilder sb = new StringBuilder("CREATE TABLE ").append(quote(table)).append(" (\n");
        List<String> parts = new ArrayList<>();
        for (ColumnInfo column : columns) {
            String type = mapType(column.typeName(), column.size(), column.digits());
            StringBuilder col = new StringBuilder("  ").append(quote(column.name())).append(' ').append(type);
            if (!column.nullable()) {
                col.append(" NOT NULL");
            }
            if (column.defaultValue() != null && !column.defaultValue().isBlank()) {
                col.append(" DEFAULT ").append(column.defaultValue());
            }
            col.append(columnSuffix(column));
            parts.add(col.toString());
        }
        if (!primaryKeys.isEmpty()) {
            List<String> quoted = new ArrayList<>();
            for (String pk : primaryKeys) {
                quoted.add(quote(pk));
            }
            parts.add("  PRIMARY KEY (" + String.join(", ", quoted) + ")");
        }
        sb.append(String.join(",\n", parts)).append("\n)");
        return sb.toString();
    }

    @Override
    public String mapType(String sourceType, int size, int digits) {
        return sourceType == null ? "varchar(255)" : sourceType.toLowerCase(Locale.ROOT);
    }

    protected static String withLength(String base, int size, int digits, boolean decimal) {
        if (decimal && digits > 0) {
            return base + "(" + size + "," + digits + ")";
        }
        if (!decimal && size > 0 && size <= 65535) {
            return base + "(" + size + ")";
        }
        return base;
    }

    protected String columnSuffix(ColumnInfo column) {
        return "";
    }
}
