package com.stack.db.backup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_backup_transfer_log")
public class DbBackupTransferLogEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String connectionId;
    private String connectionAlias;
    private String dialect;
    private String dbName;
    private String action;
    private String scope;
    private String statType;
    private String fileName;
    private String objectSummary;
    private Long rowCount;
    private Long byteSize;
    private String status;
    private Long durationMs;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
