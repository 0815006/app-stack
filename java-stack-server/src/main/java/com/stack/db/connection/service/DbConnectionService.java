package com.stack.db.connection.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.stack.common.BusinessException;
import com.stack.config.DbToolsProperties;
import com.stack.db.connection.dto.DbConnectionDtos.ConnectionRequest;
import com.stack.db.connection.dto.DbConnectionDtos.ConnectionResponse;
import com.stack.db.connection.dto.DbConnectionDtos.TableInfo;
import com.stack.db.connection.dto.DbConnectionDtos.TestResult;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.mapper.DbConnectionConfigMapper;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.secret.DbPasswordTransitService;
import com.stack.db.secret.DbSecretCipher;
import com.stack.db.secret.DbSecretPurpose;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class DbConnectionService {

    private static final String ACTIVE = "ACTIVE";
    private static final String DELETED = "DELETED";

    private final DbConnectionConfigMapper mapper;
    private final DbPasswordTransitService transitService;
    private final DbSecretCipher secretCipher;
    private final DatabaseDialectRegistry dialectRegistry;
    private final JdbcConnectionFactory connectionFactory;
    private final DbToolsProperties properties;

    public DbConnectionService(DbConnectionConfigMapper mapper, DbPasswordTransitService transitService,
                               DbSecretCipher secretCipher, DatabaseDialectRegistry dialectRegistry,
                               JdbcConnectionFactory connectionFactory, DbToolsProperties properties) {
        this.mapper = mapper;
        this.transitService = transitService;
        this.secretCipher = secretCipher;
        this.dialectRegistry = dialectRegistry;
        this.connectionFactory = connectionFactory;
        this.properties = properties;
    }

    public List<ConnectionResponse> list(String userId) {
        return mapper.selectList(new LambdaQueryWrapper<DbConnectionConfigEntity>()
                        .eq(DbConnectionConfigEntity::getUserId, userId)
                        .eq(DbConnectionConfigEntity::getStatus, ACTIVE)
                        .orderByDesc(DbConnectionConfigEntity::getCreateTime))
                .stream().map(DbConnectionService::toResponse).toList();
    }

    public ConnectionResponse create(String userId, ConnectionRequest request) {
        validateDialect(request.dialect());
        if (isBlank(request.passwordCipher()) || isBlank(request.challengeToken())) {
            throw new BusinessException(400, "新增连接必须提供密码");
        }
        String password = transitService.decrypt(request.passwordCipher(), request.challengeToken(),
                DbSecretPurpose.CREATE_CONNECTION, userId);
        ensureAliasAvailable(userId, request.alias(), null);
        DbConnectionConfigEntity entity = new DbConnectionConfigEntity();
        entity.setUserId(userId);
        apply(entity, request);
        entity.setPasswordEnc(secretCipher.encrypt(password));
        entity.setStatus(ACTIVE);
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateTime(LocalDateTime.now());
        mapper.insert(entity);
        return toResponse(entity);
    }

    public ConnectionResponse update(String userId, String id, ConnectionRequest request) {
        validateDialect(request.dialect());
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        ensureAliasAvailable(userId, request.alias(), id);
        if (!isBlank(request.passwordCipher()) || !isBlank(request.challengeToken())) {
            if (isBlank(request.passwordCipher()) || isBlank(request.challengeToken())) {
                throw new BusinessException(400, "修改密码必须同时提供密文与挑战值");
            }
            String password = transitService.decrypt(request.passwordCipher(), request.challengeToken(),
                    DbSecretPurpose.UPDATE_CONNECTION, userId);
            entity.setPasswordEnc(secretCipher.encrypt(password));
        }
        apply(entity, request);
        entity.setUpdateTime(LocalDateTime.now());
        mapper.updateById(entity);
        return toResponse(entity);
    }

    public void delete(String userId, String id) {
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        String suffix = "#del#" + id;
        String alias = entity.getAlias();
        int maxPrefix = Math.max(0, 64 - suffix.length());
        if (alias.length() > maxPrefix) {
            alias = alias.substring(0, maxPrefix);
        }
        entity.setAlias(alias + suffix);
        entity.setStatus(DELETED);
        entity.setUpdateTime(LocalDateTime.now());
        mapper.updateById(entity);
    }

    public TestResult testExisting(String userId, String id) {
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        return test(entity, decryptPassword(entity));
    }

    public TestResult testUnsaved(String userId, ConnectionRequest request) {
        validateDialect(request.dialect());
        if (isBlank(request.passwordCipher()) || isBlank(request.challengeToken())) {
            throw new BusinessException(400, "测试连接必须提供密码");
        }
        String password = transitService.decrypt(request.passwordCipher(), request.challengeToken(),
                DbSecretPurpose.TEST_CONNECTION, userId);
        DbConnectionConfigEntity entity = new DbConnectionConfigEntity();
        apply(entity, request);
        return test(entity, password);
    }

    public List<String> listDatabases(String userId, String id) {
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        DatabaseDialect dialect = dialectRegistry.get(entity.getDialect());
        try (Connection connection = connectionFactory.open(entity, decryptPassword(entity))) {
            return dialect.listDatabases(connection);
        } catch (Exception exception) {
            throw new BusinessException(42003, "连接数据库失败: " + safeMessage(exception));
        }
    }

    public List<String> listTables(String userId, String id, String dbName) {
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        String database = isBlank(dbName) ? entity.getDbName() : dbName;
        if (isBlank(database)) {
            throw new BusinessException(400, "缺少数据库名");
        }
        DatabaseDialect dialect = dialectRegistry.get(entity.getDialect());
        try (Connection connection = connectionFactory.open(entity, decryptPassword(entity))) {
            return dialect.listTables(connection, database);
        } catch (Exception exception) {
            throw new BusinessException(42003, "读取表清单失败: " + safeMessage(exception));
        }
    }

    public List<TableInfo> listTableInfo(String userId, String id, String dbName) {
        DbConnectionConfigEntity entity = requireOwned(id, userId);
        String database = isBlank(dbName) ? entity.getDbName() : dbName;
        if (isBlank(database)) {
            throw new BusinessException(400, "缺少数据库名");
        }
        DatabaseDialect dialect = dialectRegistry.get(entity.getDialect());
        try (Connection connection = connectionFactory.open(entity, decryptPassword(entity))) {
            List<String> tables = dialect.listTables(connection, database);
            java.util.Map<String, String> comments = dialect.listTableComments(connection, database);
            return tables.stream().map(name -> new TableInfo(name, comments.getOrDefault(name, ""))).toList();
        } catch (Exception exception) {
            throw new BusinessException(42003, "读取表元数据失败: " + safeMessage(exception));
        }
    }

    public DbConnectionConfigEntity requireOwned(String connectionId, String userId) {
        DbConnectionConfigEntity entity = connectionId == null ? null : mapper.selectById(connectionId);
        if (entity == null || !userId.equals(entity.getUserId()) || !ACTIVE.equals(entity.getStatus())) {
            throw new BusinessException(42001, "连接不存在或无权限");
        }
        return entity;
    }

    public String decryptPassword(DbConnectionConfigEntity entity) {
        return secretCipher.decrypt(entity.getPasswordEnc());
    }

    private TestResult test(DbConnectionConfigEntity entity, String password) {
        DatabaseDialect dialect = dialectRegistry.get(entity.getDialect());
        try (Connection connection = connectionFactory.open(entity, password);
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(properties.getQueryTimeoutSeconds());
            try (ResultSet rs = statement.executeQuery(dialect.testSql())) {
                rs.next();
            }
            return new TestResult(true, "连接成功");
        } catch (Exception exception) {
            return new TestResult(false, "连接失败: " + safeMessage(exception));
        }
    }

    private void ensureAliasAvailable(String userId, String alias, String excludeId) {
        LambdaQueryWrapper<DbConnectionConfigEntity> query = new LambdaQueryWrapper<DbConnectionConfigEntity>()
                .eq(DbConnectionConfigEntity::getUserId, userId)
                .eq(DbConnectionConfigEntity::getAlias, alias);
        if (excludeId != null) {
            query.ne(DbConnectionConfigEntity::getId, excludeId);
        }
        if (mapper.selectCount(query) > 0) {
            throw new BusinessException(42004, "连接别名已存在");
        }
    }

    private void validateDialect(String dialect) {
        try {
            dialectRegistry.get(dialect.toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            throw new BusinessException(400, exception.getMessage());
        }
    }

    private void apply(DbConnectionConfigEntity entity, ConnectionRequest request) {
        entity.setAlias(request.alias().trim());
        entity.setDialect(request.dialect().toUpperCase(Locale.ROOT));
        entity.setHost(request.host().trim());
        entity.setPort(request.port());
        entity.setDbName(isBlank(request.dbName()) ? null : request.dbName().trim());
        entity.setUserName(request.userName().trim());
    }

    private static ConnectionResponse toResponse(DbConnectionConfigEntity entity) {
        return new ConnectionResponse(entity.getId(), entity.getAlias(), entity.getDialect(), entity.getHost(),
                entity.getPort(), entity.getDbName(), entity.getUserName(), entity.getStatus(),
                entity.getCreateTime(), entity.getUpdateTime());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null) {
            return exception.getClass().getSimpleName();
        }
        return message.length() > 200 ? message.substring(0, 200) : message;
    }
}
