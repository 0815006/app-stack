package com.stack.db.migrate.controller;

import com.stack.auth.security.CurrentUserContext;
import com.stack.common.Result;
import com.stack.db.migrate.dto.DbMigrateDtos.CompareRequest;
import com.stack.db.migrate.dto.DbMigrateDtos.CompareResponse;
import com.stack.db.migrate.dto.DbMigrateDtos.CompareTaskItem;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationRequest;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationResult;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationLogItem;
import com.stack.db.migrate.dto.DbMigrateDtos.PrecheckResponse;
import com.stack.db.migrate.service.DbCompareService;
import com.stack.db.migrate.service.DbMigrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/db/migrate")
public class DbMigrateController {

    private final DbCompareService compareService;
    private final DbMigrationService migrationService;

    public DbMigrateController(DbCompareService compareService, DbMigrationService migrationService) {
        this.compareService = compareService;
        this.migrationService = migrationService;
    }

    @PostMapping("/structure/compare")
    public Result<CompareResponse> structureCompare(@RequestBody CompareRequest request) {
        return Result.success(compareService.structureCompare(CurrentUserContext.requireUserId(), request));
    }

    @PostMapping("/row-count/compare")
    public Result<CompareResponse> rowCountCompare(@RequestBody CompareRequest request) {
        return Result.success(compareService.rowCountCompare(CurrentUserContext.requireUserId(), request));
    }

    @PostMapping("/full-data/compare")
    public Result<CompareResponse> fullDataCompare(@RequestBody CompareRequest request) {
        return Result.success(compareService.fullDataCompare(CurrentUserContext.requireUserId(), request));
    }

    @GetMapping("/tasks")
    public Result<List<CompareTaskItem>> tasks(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return Result.success(compareService.tasks(CurrentUserContext.requireUserId(), page, size));
    }

    @PostMapping("/precheck")
    public Result<PrecheckResponse> precheck(@RequestBody MigrationRequest request) {
        return Result.success(migrationService.precheck(CurrentUserContext.requireUserId(), request));
    }

    @PostMapping("/execute")
    public Result<MigrationResult> execute(@RequestBody MigrationRequest request) {
        return Result.success(migrationService.execute(CurrentUserContext.requireUserId(), request));
    }

    @GetMapping("/logs")
    public Result<List<MigrationLogItem>> logs(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return Result.success(migrationService.logs(CurrentUserContext.requireUserId(), page, size));
    }
}
