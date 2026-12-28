package com.stack.db.migrate.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stack.common.BusinessException;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.migrate.dto.DbMigrateDtos.ArtifactItem;
import com.stack.db.migrate.dto.DbMigrateDtos.CleanupResult;
import com.stack.db.migrate.entity.DbCreatedObjectEntity;
import com.stack.db.migrate.entity.DbMigrationLogEntity;
import com.stack.db.migrate.mapper.DbCreatedObjectMapper;
import com.stack.db.migrate.mapper.DbMigrationLogMapper;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class DbCleanupService {

    private final DbCreatedObjectMapper artifactMapper;
    private final DbMigrationLogMapper logMapper;
    private final DbConnectionService connectionService;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;

    public DbCleanupService(DbCreatedObjectMapper artifactMapper, DbMigrationLogMapper logMapper,
                            DbConnectionService connectionService, DatabaseDialectRegistry dialectRegistry,
                            JdbcConnectionFactory connectionFactory) {
        this.artifactMapper = artifactMapper;
        this.logMapper = logMapper;
        this.connectionService = connectionService;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
    }

    public List<ArtifactItem> artifacts(String userId, String connectionId) {
        DbConnectionConfigEntity config = connectionService.requireOwned(connectionId, userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        List<DbCreatedObjectEntity> list = artifactMapper.selectList(new LambdaQueryWrapper<DbCreatedObjectEntity>()
                .eq(DbCreatedObjectEntity::getUserId, userId)
                .eq(DbCreatedObjectEntity::getConnectionId, connectionId)
                .eq(DbCreatedObjectEntity::getStatus, "ORPHAN")
                .orderByDesc(DbCreatedObjectEntity::getCreateTime));
        List<ArtifactItem> items = new ArrayList<>();
        try {
            for (DbCreatedObjectEntity entity : list) {
                try (Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), entity.getDbName())) {
                    boolean exists = dialect.tableExists(connection, entity.getDbName(), entity.getTableName());
                    items.add(new ArtifactItem(entity.getId(), entity.getConnectionId(), entity.getDbName(), entity.getTableName(),
                            entity.getTaskType(), entity.getTaskId(), exists, entity.getCreateTime()));
                }
            }
        } catch (Exception exception) {
            throw new BusinessException(45001, "检查残留对象失败: " + safeMessage(exception));
        }
        return items;
    }

    public CleanupResult drop(String userId, String artifactId, String confirmTableName) {
        DbCreatedObjectEntity entity = artifactMapper.selectById(artifactId);
        if (entity == null || !userId.equals(entity.getUserId()) || !"ORPHAN".equals(entity.getStatus())) {
            throw new BusinessException(45002, "资源不存在或无权限");
        }
        if (!entity.getTableName().equals(confirmTableName)) {
            throw new BusinessException(45003, "确认表名不一致");
        }
        DbConnectionConfigEntity config = connectionService.requireOwned(entity.getConnectionId(), userId);
        DatabaseDialect dialect = dialectRegistry.get(config.getDialect());
        String message;
        try (Connection connection = connectionFactory.open(config, connectionService.decryptPassword(config), entity.getDbName())) {
            boolean exists = dialect.tableExists(connection, entity.getDbName(), entity.getTableName());
            if (exists) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("DROP TABLE " + dialect.quote(entity.getTableName()));
                }
                message = "已删除残留表";
            } else {
                message = "对象已不存在，已标记清理";
            }
        } catch (Exception exception) {
            throw new BusinessException(45004, "清理失败: " + safeMessage(exception));
        }
        entity.setStatus("DROPPED");
        entity.setUpdateTime(LocalDateTime.now());
        artifactMapper.updateById(entity);
        DbMigrationLogEntity log = new DbMigrationLogEntity();
        log.setUserId(userId);
        log.setConnectionId(config.getId());
        log.setConnectionAlias(config.getAlias());
        log.setDialect(config.getDialect());
        log.setDbName(entity.getDbName());
        log.setAction("CLEANUP_DROP");
        log.setTableSummary(entity.getTableName());
        log.setStatus("SUCCESS");
        log.setDurationMs(0L);
        log.setCreateTime(LocalDateTime.now());
        log.setUpdateTime(LocalDateTime.now());
        logMapper.insert(log);
        return new CleanupResult(entity.getId(), "DROPPED", message);
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message;
    }
}
