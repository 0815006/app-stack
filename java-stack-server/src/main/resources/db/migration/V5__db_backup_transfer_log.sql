-- 数据库备份恢复：导出/导入操作日志。

CREATE TABLE db_backup_transfer_log (
    id VARCHAR(32) NOT NULL COMMENT '日志主键',
    user_id VARCHAR(32) NOT NULL COMMENT '操作者用户 ID',
    connection_id VARCHAR(32) NOT NULL COMMENT '连接 ID',
    connection_alias VARCHAR(64) NOT NULL COMMENT '连接别名快照',
    dialect VARCHAR(16) NOT NULL COMMENT '引擎方言快照',
    db_name VARCHAR(128) NULL COMMENT '数据库名',
    action VARCHAR(16) NOT NULL COMMENT '动作：EXPORT/IMPORT',
    scope VARCHAR(16) NOT NULL COMMENT '范围：DATABASE/TABLES/EXTRA',
    stat_type VARCHAR(16) NULL COMMENT '统计方式：ESTIMATE/EXACT（仅导出）',
    file_name VARCHAR(255) NULL COMMENT '文件名',
    object_summary VARCHAR(512) NULL COMMENT '对象摘要',
    row_count BIGINT NULL COMMENT '行数',
    byte_size BIGINT NULL COMMENT '字节数',
    status VARCHAR(16) NOT NULL COMMENT '状态：RUNNING/SUCCESS/FAILED',
    duration_ms BIGINT NULL COMMENT '耗时毫秒',
    error_message VARCHAR(512) NULL COMMENT '脱敏错误信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_db_backup_log_user_time (user_id, create_time),
    KEY idx_db_backup_log_connection (connection_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据库备份恢复操作日志表';
