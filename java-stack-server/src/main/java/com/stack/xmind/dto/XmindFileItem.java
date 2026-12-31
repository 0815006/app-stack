package com.stack.xmind.dto;

import java.time.LocalDateTime;

/**
 * XMind 文件列表项。
 */
public record XmindFileItem(String fileName, String originalName, long fileSize,
                            LocalDateTime createTime, LocalDateTime updateTime) {
}
