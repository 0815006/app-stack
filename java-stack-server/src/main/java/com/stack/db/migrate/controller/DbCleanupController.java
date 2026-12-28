package com.stack.db.migrate.controller;

import com.stack.auth.security.CurrentUserContext;
import com.stack.common.Result;
import com.stack.db.migrate.dto.DbMigrateDtos.ArtifactItem;
import com.stack.db.migrate.dto.DbMigrateDtos.CleanupResult;
import com.stack.db.migrate.service.DbCleanupService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/db/cleanup")
public class DbCleanupController {

    private final DbCleanupService service;

    public DbCleanupController(DbCleanupService service) {
        this.service = service;
    }

    @GetMapping("/artifacts")
    public Result<List<ArtifactItem>> artifacts(@RequestParam String connectionId) {
        return Result.success(service.artifacts(CurrentUserContext.requireUserId(), connectionId));
    }

    @PostMapping("/drop")
    public Result<CleanupResult> drop(@RequestBody DropRequest request) {
        return Result.success(service.drop(CurrentUserContext.requireUserId(), request.artifactId(), request.confirmTableName()));
    }

    public record DropRequest(String artifactId, String confirmTableName) {
    }
}
