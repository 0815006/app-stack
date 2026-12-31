package com.stack.textextract.dto;

/**
 * 文本提取文件上传结果。
 */
public record TextExtractFileUploaded(String fileName, String originalName, long fileSize, String fileType) {
}
