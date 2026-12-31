package com.stack.xmind.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * XMind 编辑器文件元数据，文件本体落盘，本表控制归属。
 */
@Data
@TableName("xmind_file")
public class XmindFileEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String fileName;
    private String originalName;
    private Long fileSize;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
