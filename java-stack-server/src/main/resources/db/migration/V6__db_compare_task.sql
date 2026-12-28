-- 数据库迁移比对：任务与逐表结果。

CREATE TABLE db_compare_task (
    id VARCHAR(32) NOT NULL COMMENT '任务主键',
    user_id VARCHAR(32) NOT NULL COMMENT '操作者用户 ID',
    source_connection_id VARCHAR(32) NOT NULL COMMENT '源连接 ID',
    source_db VARCHAR(128) NOT NULL COMMENT '源数据库',
    target_connection_id VARCHAR(32) NOT NULL COMMENT '目标连接 ID',
    target_db VARCHAR(128) NOT NULL COMMENT '目标数据库',
    compare_type VARCHAR(24) NOT NULL COMMENT '比对类型：STRUCTURE/ROW_COUNT/FULL_DATA',
    table_summary VARCHAR(512) NULL COMMENT '表范围摘要',
    status VARCHAR(16) NOT NULL COMMENT '状态：SUCCESS/FAILED',
    error_message VARCHAR(512) NULL COMMENT '脱敏错误信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_db_compare_task_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据库比对任务表';

CREATE TABLE db_compare_result (
    id VARCHAR(32) NOT NULL COMMENT '结果主键',
    task_id VARCHAR(32) NOT NULL COMMENT '比对任务 ID',
    table_name VARCHAR(128) NOT NULL COMMENT '表名',
    status VARCHAR(24) NOT NULL COMMENT '结果状态：SAME/DIFFERENT/UNSUPPORTED/ERROR',
    source_exists TINYINT(1) NOT NULL DEFAULT 0 COMMENT '源表是否存在',
    target_exists TINYINT(1) NOT NULL DEFAULT 0 COMMENT '目标表是否存在',
    structure_diff VARCHAR(1024) NULL COMMENT '结构差异摘要',
    source_rows BIGINT NULL COMMENT '源表行数',
    target_rows BIGINT NULL COMMENT '目标表行数',
    data_diff VARCHAR(1024) NULL COMMENT '数据差异摘要',
    skip_reason VARCHAR(512) NULL COMMENT '跳过或不支持原因',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_db_compare_result_task (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据库比对逐表结果表';
