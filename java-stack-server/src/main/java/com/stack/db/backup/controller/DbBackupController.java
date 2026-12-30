package com.stack.db.backup.controller;

import com.stack.auth.security.CurrentUserContext;
import com.stack.common.Result;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeResponse;
import com.stack.db.backup.dto.DbBackupDtos.ExportExtraRequest;
import com.stack.db.backup.dto.DbBackupDtos.ExportRequest;
import com.stack.db.backup.dto.DbBackupDtos.ImportResult;
import com.stack.db.backup.dto.DbBackupDtos.LogItem;
import com.stack.db.backup.dto.DbBackupDtos.PageResponse;
import com.stack.db.backup.dto.DbBackupDtos.SizeRequest;
import com.stack.db.backup.dto.DbBackupDtos.SizeResponse;
import com.stack.db.backup.service.DbBackupExportService;
import com.stack.db.backup.service.DbBackupImportService;
import com.stack.db.backup.service.DbBackupLogService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/db/backup")
public class DbBackupController {

    private final DbBackupExportService exportService;
    private final DbBackupImportService importService;
    private final DbBackupLogService logService;

    public DbBackupController(DbBackupExportService exportService, DbBackupImportService importService,
                              DbBackupLogService logService) {
        this.exportService = exportService;
        this.importService = importService;
        this.logService = logService;
    }

    @PostMapping("/size")
    public Result<SizeResponse> size(@RequestBody SizeRequest request) {
        return Result.success(exportService.size(CurrentUserContext.requireUserId(), request));
    }

    @GetMapping("/extra-objects")
    public Result<List<String>> extraObjects(@RequestParam String connectionId, @RequestParam(required = false) String dbName,
                                             @RequestParam String type) {
        return Result.success(exportService.extraObjects(CurrentUserContext.requireUserId(), connectionId, dbName, type));
    }

    @PostMapping("/export")
    public ResponseEntity<StreamingResponseBody> export(@RequestBody ExportRequest request) {
        String userId = CurrentUserContext.requireUserId();
        String fileName = exportService.exportFileName(userId, request);
        StreamingResponseBody body = outputStream -> exportService.export(userId, request, fileName, outputStream);
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "sql", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(fileName))
                .body(body);
    }

    @PostMapping("/export-extra")
    public ResponseEntity<StreamingResponseBody> exportExtra(@RequestBody ExportExtraRequest request) {
        String userId = CurrentUserContext.requireUserId();
        String fileName = exportService.exportExtraFileName(userId, request);
        StreamingResponseBody body = outputStream -> exportService.exportExtra(userId, request, fileName, outputStream);
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "sql", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(fileName))
                .body(body);
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<AnalyzeResponse> analyze(@RequestParam("files") List<MultipartFile> files) {
        CurrentUserContext.requireUserId();
        return Result.success(importService.analyze(files));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ImportResult> importFiles(@RequestParam String connectionId, @RequestParam String mode,
                                            @RequestParam(required = false) String targetDbName,
                                            @RequestParam("files") List<MultipartFile> files) {
        return Result.success(importService.importFiles(CurrentUserContext.requireUserId(), connectionId, mode, targetDbName, files));
    }

    @GetMapping("/logs")
    public Result<PageResponse<LogItem>> logs(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size,
                                              @RequestParam(required = false) String action) {
        return Result.success(logService.page(CurrentUserContext.requireUserId(), page, size, action));
    }

    private static String attachment(String fileName) {
        return ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString();
    }
}
