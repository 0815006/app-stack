package com.stack.textextract.dto;

import java.time.LocalDateTime;

/**
 * 文本提取文件列表项。
 */
public record TextExtractFileItem(String fileName, String originalName, long fileSize, String fileType,
                                  LocalDateTime createTime) {
}
