-- 斯塔克工具用户账户与一次性认证挑战值。

CREATE TABLE stack_user (
    id VARCHAR(32) NOT NULL COMMENT '用户主键',
    emp_no CHAR(7) NOT NULL COMMENT '7 位员工号，唯一且不可修改',
    name VARCHAR(50) NOT NULL COMMENT '用户姓名',
    password_hash VARCHAR(255) NOT NULL COMMENT 'Argon2id 密码哈希',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '账户状态：ACTIVE/DISABLED/LOCKED',
    failed_login_count INT NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    locked_until DATETIME(3) NULL COMMENT '账户锁定截止时间',
    password_version INT NOT NULL DEFAULT 1 COMMENT '密码版本，用于使旧会话失效',
    last_login_time DATETIME(3) NULL COMMENT '最近登录时间',
    password_changed_time DATETIME(3) NULL COMMENT '最近修改密码时间',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stack_user_emp_no (emp_no),
    KEY idx_stack_user_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='斯塔克工具用户表';

CREATE TABLE auth_challenge (
    id VARCHAR(32) NOT NULL COMMENT '挑战值主键',
    token_hash CHAR(64) NOT NULL COMMENT '挑战令牌 SHA-256 哈希',
    purpose VARCHAR(24) NOT NULL COMMENT '用途：LOGIN/REGISTER/CHANGE_PASSWORD',
    expires_at DATETIME(3) NOT NULL COMMENT '过期时间',
    used_at DATETIME(3) NULL COMMENT '消费时间',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_auth_challenge_token_hash (token_hash),
    KEY idx_auth_challenge_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='一次性认证挑战值表';
