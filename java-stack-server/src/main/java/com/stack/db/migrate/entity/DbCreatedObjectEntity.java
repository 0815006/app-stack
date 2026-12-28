package com.stack.db.migrate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_created_object")
public class DbCreatedObjectEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String connectionId;
    private String taskType;
    private String taskId;
    private String dbName;
    private String tableName;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
