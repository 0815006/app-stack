package com.stack.db.dialect;

import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class DatabaseDialectRegistry {

    public DatabaseDialect get(String dialect) {
        if (dialect == null) {
            throw new IllegalArgumentException("缺少数据库方言");
        }
        return switch (dialect.toUpperCase(Locale.ROOT)) {
            case "MYSQL" -> new MySqlDialect(false);
            case "TDSQL" -> new TdsqlDialect();
            case "POSTGRESQL" -> new PostgreSqlDialect(false);
            case "GAUSSDB" -> new GaussDbDialect();
            default -> throw new IllegalArgumentException("不支持的数据库方言: " + dialect);
        };
    }
}
