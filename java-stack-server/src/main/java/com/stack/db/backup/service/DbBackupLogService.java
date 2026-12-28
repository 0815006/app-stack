package com.stack.db.backup.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.stack.db.backup.dto.DbBackupDtos.LogItem;
import com.stack.db.backup.dto.DbBackupDtos.PageResponse;
import com.stack.db.backup.entity.DbBackupTransferLogEntity;
import com.stack.db.backup.mapper.DbBackupTransferLogMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class DbBackupLogService {

    private final DbBackupTransferLogMapper mapper;

    public DbBackupLogService(DbBackupTransferLogMapper mapper) {
        this.mapper = mapper;
    }

    public DbBackupTransferLogEntity start(String userId, String connectionId, String alias, String dialect,
                                           String dbName, String action, String scope, String statType, String fileName) {
        DbBackupTransferLogEntity entity = new DbBackupTransferLogEntity();
        entity.setUserId(userId);
        entity.setConnectionId(connectionId);
        entity.setConnectionAlias(alias);
        entity.setDialect(dialect);
        entity.setDbName(dbName);
        entity.setAction(action);
        entity.setScope(scope);
        entity.setStatType(statType);
        entity.setFileName(fileName);
        entity.setStatus("RUNNING");
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateTime(LocalDateTime.now());
        mapper.insert(entity);
        return entity;
    }

    public void finish(DbBackupTransferLogEntity entity, String status, String errorMessage, long rows, long bytes) {
        entity.setStatus(status);
        entity.setErrorMessage(errorMessage == null ? null : errorMessage.substring(0, Math.min(500, errorMessage.length())));
        entity.setRowCount(rows);
        entity.setByteSize(bytes);
        entity.setDurationMs(Duration.between(entity.getCreateTime(), LocalDateTime.now()).toMillis());
        entity.setUpdateTime(LocalDateTime.now());
        mapper.updateById(entity);
    }

    public PageResponse<LogItem> page(String userId, int page, int size, String action) {
        int current = Math.max(1, page);
        int pageSize = Math.min(100, Math.max(1, size));
        LambdaQueryWrapper<DbBackupTransferLogEntity> query = new LambdaQueryWrapper<DbBackupTransferLogEntity>()
                .eq(DbBackupTransferLogEntity::getUserId, userId)
                .eq(action != null && !action.isBlank(), DbBackupTransferLogEntity::getAction, action)
                .orderByDesc(DbBackupTransferLogEntity::getCreateTime);
        IPage<DbBackupTransferLogEntity> result = mapper.selectPage(new Page<>(current, pageSize), query);
        List<LogItem> items = result.getRecords().stream().map(entity -> new LogItem(entity.getId(),
                entity.getConnectionAlias(), entity.getDialect(), entity.getDbName(), entity.getAction(), entity.getScope(),
                entity.getStatType(), entity.getFileName(), entity.getObjectSummary(), entity.getRowCount(), entity.getByteSize(),
                entity.getStatus(), entity.getDurationMs(), entity.getErrorMessage(), entity.getCreateTime())).toList();
        return new PageResponse<>(items, result.getTotal(), current, pageSize);
    }
}
