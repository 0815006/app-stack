package com.stack.db.dialect;

/**
 * GaussDB 与 PostgreSQL 兼容，复用 PostgreSQL 方言实现。
 */
public class GaussDbDialect extends PostgreSqlDialect {
    public GaussDbDialect() {
        super(true);
    }
}
