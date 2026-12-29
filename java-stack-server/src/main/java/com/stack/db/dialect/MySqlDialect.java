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

public class MySqlDialect extends AbstractJdbcDialect {

    private final boolean tdsql;

    public MySqlDialect(boolean tdsql) {
        this.tdsql = tdsql;
    }

    @Override
    public DialectFamily family() {
        return DialectFamily.MYSQL;
    }

    @Override
    public String buildJdbcUrl(String host, int port, String database) {
        String db = database == null ? "" : database;
        return "jdbc:mysql://" + host + ":" + port + "/" + db
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false&connectTimeout=10000";
    }

    @Override
    public String testSql() {
        return "SELECT 1";
    }

    @Override
    public List<String> listDatabases(Connection connection) throws SQLException {
        List<String> databases = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("SHOW DATABASES")) {
            while (rs.next()) {
                databases.add(rs.getString(1));
            }
        }
        return databases;
    }

    @Override
    public Map<String, String> listTableComments(Connection connection, String database) throws SQLException {
        Map<String, String> comments = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT TABLE_NAME, COALESCE(TABLE_COMMENT, '') FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = ? AND TABLE_TYPE = 'BASE TABLE'")) {
            statement.setString(1, database);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    comments.put(rs.getString(1), rs.getString(2).trim());
                }
            }
        }
        return comments;
    }

    @Override
    public List<String> listExtraObjects(Connection connection, String database, String objectType) throws SQLException {
        List<String> names = new ArrayList<>();
        String type;
        switch (objectType.toUpperCase(Locale.ROOT)) {
            case "VIEW" -> type = "VIEW";
            case "PROCEDURE" -> type = "PROCEDURE";
            case "FUNCTION" -> type = "FUNCTION";
            case "TRIGGER" -> type = "TRIGGER";
            default -> {
                return names;
            }
        }
        try (ResultSet rs = connection.getMetaData().getTables(catalog(connection, database), null, "%", new String[]{type})) {
            while (rs.next()) {
                names.add(rs.getString("TABLE_NAME"));
            }
        }
        if ("TRIGGER".equals(type)) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT TRIGGER_NAME FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = ?")) {
                statement.setString(1, database);
                try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
                }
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
        if (type.equals("int") || type.equals("integer") || type.equals("bigint") || type.equals("smallint")
                || type.equals("tinyint") || type.equals("mediumint") || type.equals("float") || type.equals("double")) {
            return type;
        }
        if (type.equals("decimal") || type.equals("numeric")) {
            return withLength("decimal", size, digits, true);
        }
        if (type.equals("varchar") || type.equals("char") || type.equals("nvarchar") || type.equals("nchar")) {
            return withLength(type, size, digits, false);
        }
        return type;
    }

    @Override
    public Long estimateRows(Connection connection, String database, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT TABLE_ROWS FROM information_schema.TABLES WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?")) {
            statement.setString(1, database);
            statement.setString(2, table);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    @Override
    public Long estimateBytes(Connection connection, String database, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(DATA_LENGTH, 0) + COALESCE(INDEX_LENGTH, 0) FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?")) {
            statement.setString(1, database);
            statement.setString(2, table);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    public boolean isTdsql() {
        return tdsql;
    }

    @Override
    protected String columnSuffix(ColumnInfo column) {
        StringBuilder suffix = new StringBuilder();
        if (column.autoIncrement()) {
            suffix.append(" AUTO_INCREMENT");
        }
        if (column.comment() != null && !column.comment().isBlank()) {
            suffix.append(" COMMENT '").append(column.comment().replace("'", "''")).append('\'');
        }
        return suffix.toString();
    }
}
