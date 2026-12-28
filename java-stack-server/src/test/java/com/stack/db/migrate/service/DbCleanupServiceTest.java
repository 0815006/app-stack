package com.stack.db.migrate.service;

import com.stack.common.BusinessException;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.migrate.entity.DbCreatedObjectEntity;
import com.stack.db.migrate.mapper.DbCreatedObjectMapper;
import com.stack.db.migrate.mapper.DbMigrationLogMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DbCleanupServiceTest {

    @Test
    void shouldHideOtherUsersArtifactAndNeverOpenConnection() {
        DbCreatedObjectMapper artifactMapper = mock(DbCreatedObjectMapper.class);
        DbMigrationLogMapper logMapper = mock(DbMigrationLogMapper.class);
        DbConnectionService connectionService = mock(DbConnectionService.class);
        DatabaseDialectRegistry registry = mock(DatabaseDialectRegistry.class);
        JdbcConnectionFactory factory = mock(JdbcConnectionFactory.class);
        DbCreatedObjectEntity entity = new DbCreatedObjectEntity();
        entity.setId("artifact-1");
        entity.setUserId("user-b");
        entity.setStatus("ORPHAN");
        entity.setTableName("orders__stk123456");
        when(artifactMapper.selectById("artifact-1")).thenReturn(entity);
        DbCleanupService service = new DbCleanupService(artifactMapper, logMapper, connectionService, registry, factory);

        assertThatThrownBy(() -> service.drop("user-a", "artifact-1", "orders__stk123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("资源不存在或无权限");
        verifyNoInteractions(connectionService, registry, factory);
    }
}
