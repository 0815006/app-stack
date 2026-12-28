-- Stack 任务创建的数据库对象登记（失败残留与显式清理依据）。

CREATE TABLE db_created_object (
    id VARCHAR(32) NOT NULL COMMENT '登记主键',
    user_id VARCHAR(32) NOT NULL COMMENT '归属用户 ID',
    connection_id VARCHAR(32) NOT NULL COMMENT '目标连接 ID',
    task_type VARCHAR(16) NOT NULL COMMENT '来源任务：IMPORT/MIGRATION',
    task_id VARCHAR(32) NOT NULL COMMENT '来源任务 ID',
    db_name VARCHAR(128) NOT NULL COMMENT '数据库名',
    table_name VARCHAR(128) NOT NULL COMMENT '表名',
    status VARCHAR(16) NOT NULL COMMENT '状态：STAGING/ACTIVE/ORPHAN/DROPPED',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_db_created_object_user_conn (user_id, connection_id, status),
    KEY idx_db_created_object_task (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Stack 任务创建对象登记表';
