package com.stack.db.dialect;

import com.stack.config.DbToolsProperties;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

@Component
public class JdbcConnectionFactory {

    private final DatabaseDialectRegistry registry;
    private final DbToolsProperties properties;

    public JdbcConnectionFactory(DatabaseDialectRegistry registry, DbToolsProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    public Connection open(DbConnectionConfigEntity config, String plainPassword) throws SQLException {
        return open(config.getDialect(), config.getHost(), config.getPort(), config.getDbName(),
                config.getUserName(), plainPassword);
    }

    public Connection open(DbConnectionConfigEntity config, String plainPassword, String database) throws SQLException {
        return open(config.getDialect(), config.getHost(), config.getPort(), database,
                config.getUserName(), plainPassword);
    }

    public Connection open(String dialect, String host, int port, String database, String userName, String plainPassword) throws SQLException {
        DatabaseDialect databaseDialect = registry.get(dialect);
        Properties props = new Properties();
        props.setProperty("user", userName == null ? "" : userName);
        props.setProperty("password", plainPassword == null ? "" : plainPassword);
        props.setProperty("connectTimeout", String.valueOf(properties.getConnectTimeoutSeconds() * 1000));
        props.setProperty("loginTimeout", String.valueOf(properties.getConnectTimeoutSeconds()));
        return DriverManager.getConnection(databaseDialect.buildJdbcUrl(host, port, database), props);
    }
}
