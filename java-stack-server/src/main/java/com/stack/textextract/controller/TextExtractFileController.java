package com.stack.textextract.controller;

import com.stack.common.Result;
import com.stack.textextract.dto.TextExtractFileItem;
import com.stack.textextract.dto.TextExtractFileUploaded;
import com.stack.textextract.service.TextExtractFileService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 文本提取文件接口：全部需登录，由安全配置的 anyRequest().authenticated() 统一约束。
 */
@RestController
@RequestMapping("/api/text-extract")
public class TextExtractFileController {

    private final TextExtractFileService service;

    public TextExtractFileController(TextExtractFileService service) {
        this.service = service;
    }

    @PostMapping("/upload")
    public Result<TextExtractFileUploaded> upload(@RequestParam("file") MultipartFile file) {
        return Result.success(service.upload(file));
    }

    @GetMapping("/files")
    public Result<List<TextExtractFileItem>> list() {
        return Result.success(service.list());
    }

    @GetMapping("/file/content")
    public ResponseEntity<byte[]> content(
            @RequestParam(value = "fileName", required = false) String fileName) {
        byte[] bytes = service.loadContent(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(fileName, StandardCharsets.UTF_8)
                                .build().toString())
                .body(bytes);
    }

    @DeleteMapping("/file")
    public Result<String> delete(
            @RequestParam(value = "fileName", required = false) String fileName) {
        return Result.success(service.delete(fileName));
    }
}
