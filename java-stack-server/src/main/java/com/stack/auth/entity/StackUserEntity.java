package com.stack.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户持久化模型。
 */
@Data
@TableName("stack_user")
public class StackUserEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String empNo;
    private String name;
    private String passwordHash;
    private String status;
    private Integer failedLoginCount;
    private LocalDateTime lockedUntil;
    private Integer passwordVersion;
    private LocalDateTime lastLoginTime;
    private LocalDateTime passwordChangedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
