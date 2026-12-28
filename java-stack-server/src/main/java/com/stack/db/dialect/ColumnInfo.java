package com.stack.db.dialect;

public record ColumnInfo(
        String name,
        String typeName,
        int size,
        int digits,
        boolean nullable,
        String defaultValue,
        boolean autoIncrement,
        String comment,
        boolean primaryKey
) {
    public String signature() {
        return typeName + "(" + size + "," + digits + ")" + (nullable ? " NULL" : " NOT NULL")
                + (defaultValue == null ? "" : " DEFAULT " + defaultValue);
    }
}
