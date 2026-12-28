package com.stack.db.migrate.service;

import com.stack.common.BusinessException;
import com.stack.config.DbToolsProperties;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import com.stack.db.connection.service.DbConnectionService;
import com.stack.db.dialect.DatabaseDialect;
import com.stack.db.dialect.DatabaseDialectRegistry;
import com.stack.db.dialect.JdbcConnectionFactory;
import com.stack.db.migrate.dto.DbMigrateDtos.MigrationRequest;
import com.stack.db.migrate.mapper.DbCreatedObjectMapper;
import com.stack.db.migrate.mapper.DbMigrationLogMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DbMigrationServiceTest {

    @Test
    void shouldRejectCrossEngineMigrationBeforeOpeningConnections() {
        DbConnectionService connectionService = mock(DbConnectionService.class);
        DatabaseDialectRegistry registry = mock(DatabaseDialectRegistry.class);
        JdbcConnectionFactory factory = mock(JdbcConnectionFactory.class);
        DbConnectionConfigEntity source = connection("source", "MYSQL");
        DbConnectionConfigEntity target = connection("target", "POSTGRESQL");
        DatabaseDialect sourceDialect = mock(DatabaseDialect.class);
        DatabaseDialect targetDialect = mock(DatabaseDialect.class);
        when(connectionService.requireOwned("source", "user-a")).thenReturn(source);
        when(connectionService.requireOwned("target", "user-a")).thenReturn(target);
        when(registry.get("MYSQL")).thenReturn(sourceDialect);
        when(registry.get("POSTGRESQL")).thenReturn(targetDialect);
        when(sourceDialect.isSameFamily(targetDialect)).thenReturn(false);
        DbMigrationService service = new DbMigrationService(connectionService, registry, factory,
                mock(DbMigrationLogMapper.class), mock(DbCreatedObjectMapper.class), new DbToolsProperties());

        assertThatThrownBy(() -> service.precheck("user-a", new MigrationRequest(
                "source", "source_db", "target", "target_db", List.of("orders"), "STRUCTURE", false, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("跨引擎");
        verifyNoInteractions(factory);
    }

    private static DbConnectionConfigEntity connection(String id, String dialect) {
        DbConnectionConfigEntity entity = new DbConnectionConfigEntity();
        entity.setId(id);
        entity.setDialect(dialect);
        entity.setDbName(id + "_db");
        return entity;
    }
}
