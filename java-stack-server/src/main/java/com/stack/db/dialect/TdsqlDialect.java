package com.stack.db.dialect;

/**
 * TDSQL 与 MySQL 兼容，复用 MySQL 方言实现。
 */
public class TdsqlDialect extends MySqlDialect {
    public TdsqlDialect() {
        super(true);
    }
}
