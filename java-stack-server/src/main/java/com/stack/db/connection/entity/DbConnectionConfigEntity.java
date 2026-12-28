package com.stack.db.connection.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("db_connection_config")
public class DbConnectionConfigEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String alias;
    private String dialect;
    private String host;
    private Integer port;
    private String dbName;
    private String userName;
    private String passwordEnc;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
