package com.stack.db.dialect;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PostgreSqlDialect extends AbstractJdbcDialect {

    private final boolean gauss;

    public PostgreSqlDialect(boolean gauss) {
        this.gauss = gauss;
    }

    @Override
    public DialectFamily family() {
        return DialectFamily.POSTGRESQL;
    }

    @Override
    public String buildJdbcUrl(String host, int port, String database) {
        String db = database == null ? "" : database;
        return "jdbc:postgresql://" + host + ":" + port + "/" + db + "?connectTimeout=10";
    }

    @Override
    public String quote(String identifier) {
        return quoteDouble(identifier);
    }

    @Override
    protected String catalog(Connection connection, String database) {
        return null;
    }

    @Override
    protected String schema(Connection connection, String database) {
        return "public";
    }

    @Override
    public String testSql() {
        return "SELECT 1";
    }

    @Override
    public List<String> listDatabases(Connection connection) throws SQLException {
        List<String> databases = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT datname FROM pg_database WHERE datistemplate = false")) {
            while (rs.next()) {
                databases.add(rs.getString(1));
            }
        }
        return databases;
    }

    @Override
    public Map<String, String> listTableComments(Connection connection, String database) throws SQLException {
        Map<String, String> comments = new LinkedHashMap<>();
        String sql = "SELECT c.relname, COALESCE(obj_description(c.oid, 'pg_class'), '') "
                + "FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace "
                + "WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p')";
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                comments.put(rs.getString(1), rs.getString(2).trim());
            }
        }
        return comments;
    }

    @Override
    public List<String> listExtraObjects(Connection connection, String database, String objectType) throws SQLException {
        List<String> names = new ArrayList<>();
        String type = objectType.toUpperCase(Locale.ROOT);
        String sql;
        switch (type) {
            case "VIEW" -> sql = "SELECT table_name FROM information_schema.views WHERE table_schema = 'public'";
            case "PROCEDURE" -> sql = "SELECT routine_name FROM information_schema.routines WHERE routine_schema = 'public' AND routine_type = 'PROCEDURE'";
            case "FUNCTION" -> sql = "SELECT routine_name FROM information_schema.routines WHERE routine_schema = 'public' AND routine_type = 'FUNCTION'";
            case "TRIGGER" -> sql = "SELECT trigger_name FROM information_schema.triggers WHERE trigger_schema = 'public'";
            default -> {
                return names;
            }
        }
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }
        return names;
    }

    @Override
    public String mapType(String sourceType, int size, int digits) {
        String type = sourceType == null ? "varchar" : sourceType.toLowerCase(Locale.ROOT);
        if (type.contains(" ")) {
            type = type.substring(0, type.indexOf(' '));
        }
        return switch (type) {
            case "tinyint" -> "smallint";
            case "mediumint", "int", "integer" -> "integer";
            case "bigint" -> "bigint";
            case "smallint" -> "smallint";
            case "bit", "year" -> "smallint";
            case "float" -> "real";
            case "double" -> "double precision";
            case "decimal", "numeric" -> withLength("numeric", size, digits, true);
            case "datetime", "timestamp" -> "timestamp";
            case "date" -> "date";
            case "time" -> "time";
            case "blob", "tinyblob", "mediumblob", "longblob", "binary", "varbinary" -> "bytea";
            case "json" -> "jsonb";
            case "enum", "set" -> "varchar(255)";
            case "text", "tinytext", "mediumtext", "longtext", "clob" -> "text";
            case "varchar", "char", "nvarchar", "nchar" -> withLength(type.startsWith("n") ? type.substring(1) : type, size, digits, false);
            default -> type;
        };
    }

    @Override
    public Long estimateRows(Connection connection, String database, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT GREATEST(c.reltuples::bigint, 0) FROM pg_class c "
                        + "JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'public' AND c.relname = ?")) {
            statement.setString(1, table);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    @Override
    public Long estimateBytes(Connection connection, String database, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_total_relation_size(c.oid) FROM pg_class c "
                        + "JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'public' AND c.relname = ?")) {
            statement.setString(1, table);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    public boolean isGauss() {
        return gauss;
    }
}
