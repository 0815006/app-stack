package com.stack.textextract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文本提取工具上传文件元数据，文件本体落盘，本表控制归属。
 */
@Data
@TableName("text_extract_file")
public class TextExtractFileEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String userId;
    private String fileName;
    private String originalName;
    private Long fileSize;
    private String fileType;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
