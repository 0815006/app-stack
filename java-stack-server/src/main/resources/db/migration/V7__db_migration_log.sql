-- 数据库迁移执行日志。

CREATE TABLE db_migration_log (
    id VARCHAR(32) NOT NULL COMMENT '日志主键',
    user_id VARCHAR(32) NOT NULL COMMENT '操作者用户 ID',
    connection_id VARCHAR(32) NOT NULL COMMENT '目标连接 ID',
    connection_alias VARCHAR(64) NOT NULL COMMENT '目标连接别名快照',
    dialect VARCHAR(16) NOT NULL COMMENT '目标引擎方言快照',
    db_name VARCHAR(128) NOT NULL COMMENT '目标数据库',
    action VARCHAR(24) NOT NULL COMMENT '动作：MIGRATE/CLEANUP_DROP',
    mode VARCHAR(24) NULL COMMENT '迁移模式：STRUCTURE/DATA/STRUCTURE_AND_DATA',
    table_summary VARCHAR(1024) NULL COMMENT '涉及表摘要',
    dropped_tables VARCHAR(1024) NULL COMMENT '被删除重建的表名清单',
    status VARCHAR(16) NOT NULL COMMENT '状态：RUNNING/SUCCESS/FAILED',
    duration_ms BIGINT NULL COMMENT '耗时毫秒',
    error_message VARCHAR(512) NULL COMMENT '脱敏错误信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_db_migration_log_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据库迁移执行日志表';
