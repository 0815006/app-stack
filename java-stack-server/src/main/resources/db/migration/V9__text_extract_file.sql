-- 文本提取工具上传文件元数据：文件本体落盘，本表控制文件归属。

CREATE TABLE text_extract_file (
    id            VARCHAR(32)  NOT NULL COMMENT '主键，雪花 ID',
    user_id       VARCHAR(32)  NOT NULL COMMENT '归属用户 ID',
    file_name     VARCHAR(255) NOT NULL COMMENT '存储文件名，重名时追加毫秒时间戳',
    original_name VARCHAR(255) NOT NULL COMMENT '用户上传时的原始文件名',
    file_size     BIGINT       NOT NULL COMMENT '文件大小（字节）',
    file_type     VARCHAR(10)  NOT NULL COMMENT '文件类型：word / excel',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_text_extract_file (user_id, file_name),
    KEY idx_text_extract_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文本提取工具上传文件元数据';
