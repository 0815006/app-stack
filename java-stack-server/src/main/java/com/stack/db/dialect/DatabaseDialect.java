package com.stack.db.dialect;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * 数据库方言：负责 URL、标识符、元数据读取与建表语句生成。
 */
public interface DatabaseDialect {

    DialectFamily family();

    String buildJdbcUrl(String host, int port, String database);

    String quote(String identifier);

    boolean isSameFamily(DatabaseDialect other);

    String testSql();

    List<String> listDatabases(Connection connection) throws SQLException;

    List<String> listTables(Connection connection, String database) throws SQLException;

    Map<String, String> listTableComments(Connection connection, String database) throws SQLException;

    List<String> listExtraObjects(Connection connection, String database, String objectType) throws SQLException;

    boolean tableExists(Connection connection, String database, String table) throws SQLException;

    List<ColumnInfo> listColumns(Connection connection, String database, String table) throws SQLException;

    List<IndexInfo> listIndexes(Connection connection, String database, String table) throws SQLException;

    List<String> listPrimaryKeys(Connection connection, String database, String table) throws SQLException;

    String buildCreateTableSql(Connection connection, String database, String table) throws SQLException;

    String buildCreateTableSqlFromSource(Connection sourceConnection, DatabaseDialect sourceDialect,
                                         String sourceDatabase, String table) throws SQLException;

    List<IndexInfo> buildIndexesFromSource(Connection sourceConnection, DatabaseDialect sourceDialect,
                                           String sourceDatabase, String table) throws SQLException;

    String mapType(String sourceType, int size, int digits);

    default Long estimateRows(Connection connection, String database, String table) throws SQLException {
        return null;
    }

    default Long estimateBytes(Connection connection, String database, String table) throws SQLException {
        return null;
    }
}
