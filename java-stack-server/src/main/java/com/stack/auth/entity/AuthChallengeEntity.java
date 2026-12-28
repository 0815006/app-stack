package com.stack.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一次性认证挑战值持久化模型。
 */
@Data
@TableName("auth_challenge")
public class AuthChallengeEntity {

    @TableId(type = IdType.INPUT)
    private String id;
    private String tokenHash;
    private String userId;
    private String purpose;
    private LocalDateTime expiresAt;
    private LocalDateTime usedAt;
    private LocalDateTime createTime;
}
