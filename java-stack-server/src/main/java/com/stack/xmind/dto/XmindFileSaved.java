package com.stack.xmind.dto;

import java.time.LocalDateTime;

/**
 * XMind 文件上传、新建、保存后的结果。
 */
public record XmindFileSaved(String fileName, String originalName, long fileSize, LocalDateTime updateTime) {
}
