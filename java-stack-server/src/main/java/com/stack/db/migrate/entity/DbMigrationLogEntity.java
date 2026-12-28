package com.stack.db.migrate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_migration_log")
public class DbMigrationLogEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String connectionId;
    private String connectionAlias;
    private String dialect;
    private String dbName;
    private String action;
    private String mode;
    private String tableSummary;
    private String droppedTables;
    private String status;
    private Long durationMs;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
