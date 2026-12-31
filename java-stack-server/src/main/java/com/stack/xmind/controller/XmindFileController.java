package com.stack.xmind.controller;

import com.stack.common.Result;
import com.stack.xmind.dto.XmindFileCreateRequest;
import com.stack.xmind.dto.XmindFileItem;
import com.stack.xmind.dto.XmindFileSaved;
import com.stack.xmind.service.XmindFileService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * XMind 编辑器接口：全部需登录，由安全配置的 anyRequest().authenticated() 统一约束。
 */
@RestController
@RequestMapping("/api/xmind")
public class XmindFileController {

    private final XmindFileService service;

    public XmindFileController(XmindFileService service) {
        this.service = service;
    }

    @PostMapping("/upload")
    public Result<XmindFileSaved> upload(@RequestParam("file") MultipartFile file) {
        return Result.success(service.upload(file));
    }

    @PostMapping("/file")
    public Result<XmindFileSaved> create(@RequestBody XmindFileCreateRequest request) {
        return Result.success(service.create(request == null ? null : request.fileName()));
    }

    @GetMapping("/files")
    public Result<List<XmindFileItem>> list() {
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

    @PutMapping(value = "/file/content", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<XmindFileSaved> save(
            @RequestParam(value = "fileName", required = false) String fileName,
            @RequestParam("file") MultipartFile file) {
        return Result.success(service.save(fileName, file));
    }

    @DeleteMapping("/file")
    public Result<String> delete(
            @RequestParam(value = "fileName", required = false) String fileName) {
        return Result.success(service.delete(fileName));
    }
}
