-- XMind 编辑器文件元数据：文件本体落盘，本表控制文件归属。

CREATE TABLE xmind_file (
    id            VARCHAR(32)  NOT NULL COMMENT '主键，雪花 ID',
    user_id       VARCHAR(32)  NOT NULL COMMENT '归属用户 ID',
    file_name     VARCHAR(255) NOT NULL COMMENT '存储文件名（含 .xmind），重名时追加毫秒时间戳',
    original_name VARCHAR(255) NOT NULL COMMENT '用户上传/新建时的原始文件名',
    file_size     BIGINT       NOT NULL COMMENT '文件大小（字节）',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_xmind_file (user_id, file_name),
    KEY idx_xmind_file_user_time (user_id, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='XMind 编辑器文件元数据';
