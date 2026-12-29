package com.stack.db.connection.controller;

import com.stack.auth.security.CurrentUserContext;
import com.stack.common.Result;
import com.stack.db.connection.dto.DbConnectionDtos.ConnectionRequest;
import com.stack.db.connection.dto.DbConnectionDtos.ConnectionResponse;
import com.stack.db.connection.dto.DbConnectionDtos.TableInfo;
import com.stack.db.connection.dto.DbConnectionDtos.TestResult;
import com.stack.db.connection.service.DbConnectionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/db/connections")
public class DbConnectionController {

    private final DbConnectionService service;

    public DbConnectionController(DbConnectionService service) {
        this.service = service;
    }

    @GetMapping
    public Result<List<ConnectionResponse>> list() {
        return Result.success(service.list(CurrentUserContext.requireUserId()));
    }

    @PostMapping
    public Result<ConnectionResponse> create(@Valid @RequestBody ConnectionRequest request) {
        return Result.success(service.create(CurrentUserContext.requireUserId(), request));
    }

    @PutMapping("/{id}")
    public Result<ConnectionResponse> update(@PathVariable String id, @Valid @RequestBody ConnectionRequest request) {
        return Result.success(service.update(CurrentUserContext.requireUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(CurrentUserContext.requireUserId(), id);
        return Result.success();
    }

    @PostMapping("/{id}/test")
    public Result<TestResult> test(@PathVariable String id) {
        return Result.success(service.testExisting(CurrentUserContext.requireUserId(), id));
    }

    @PostMapping("/test")
    public Result<TestResult> testUnsaved(@Valid @RequestBody ConnectionRequest request) {
        return Result.success(service.testUnsaved(CurrentUserContext.requireUserId(), request));
    }

    @GetMapping("/{id}/databases")
    public Result<List<String>> databases(@PathVariable String id) {
        return Result.success(service.listDatabases(CurrentUserContext.requireUserId(), id));
    }

    @GetMapping("/{id}/tables")
    public Result<List<String>> tables(@PathVariable String id, @RequestParam(required = false) String dbName) {
        return Result.success(service.listTables(CurrentUserContext.requireUserId(), id, dbName));
    }

    @GetMapping("/{id}/table-info")
    public Result<List<TableInfo>> tableInfo(@PathVariable String id, @RequestParam(required = false) String dbName) {
        return Result.success(service.listTableInfo(CurrentUserContext.requireUserId(), id, dbName));
    }
}
