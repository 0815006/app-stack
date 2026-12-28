package com.stack.db.migrate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_compare_task")
public class DbCompareTaskEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String sourceConnectionId;
    private String sourceDb;
    private String targetConnectionId;
    private String targetDb;
    private String compareType;
    private String tableSummary;
    private String status;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
