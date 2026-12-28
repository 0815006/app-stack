-- 数据库工具箱：连接配置与挑战值用户绑定。

ALTER TABLE auth_challenge
    ADD COLUMN user_id VARCHAR(32) NULL COMMENT '数据库凭据挑战值绑定的用户 ID；认证用途为空' AFTER token_hash,
    ADD KEY idx_auth_challenge_user (user_id);

CREATE TABLE db_connection_config (
    id VARCHAR(32) NOT NULL COMMENT '连接主键',
    user_id VARCHAR(32) NOT NULL COMMENT '归属用户 ID',
    alias VARCHAR(64) NOT NULL COMMENT '连接别名',
    dialect VARCHAR(16) NOT NULL COMMENT '引擎方言：MYSQL/TDSQL/POSTGRESQL/GAUSSDB',
    host VARCHAR(255) NOT NULL COMMENT '主机地址',
    port INT NOT NULL COMMENT '端口',
    db_name VARCHAR(128) NULL COMMENT '默认数据库',
    user_name VARCHAR(128) NOT NULL COMMENT '数据库用户名',
    password_enc VARCHAR(512) NOT NULL COMMENT '连接密码密文：Base64(IV+密文)',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/DELETED',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_db_connection_user_alias (user_id, alias),
    KEY idx_db_connection_user_status (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据库连接配置表';
