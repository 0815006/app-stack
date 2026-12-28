package com.stack.db.migrate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_compare_result")
public class DbCompareResultEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String taskId;
    private String tableName;
    private String status;
    private Boolean sourceExists;
    private Boolean targetExists;
    private String structureDiff;
    private Long sourceRows;
    private Long targetRows;
    private String dataDiff;
    private String skipReason;
    private LocalDateTime createTime;
}
