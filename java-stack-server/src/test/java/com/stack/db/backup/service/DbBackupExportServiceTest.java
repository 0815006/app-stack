package com.stack.db.backup.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class DbBackupExportServiceTest {

    @Test
    void shouldBuildSqlFileNameByExportScope() {
        LocalDateTime time = LocalDateTime.of(2026, 12, 30, 9, 8, 7);

        assertThat(DbBackupExportService.buildFileName("stack_db", "ALL", time))
                .isEqualTo("stack_db_ALL_20261230090807.sql");
        assertThat(DbBackupExportService.buildFileName("stack_db", "PART", time))
                .isEqualTo("stack_db_PART_20261230090807.sql");
        assertThat(DbBackupExportService.buildFileName("stack_db", "MORE", time))
                .isEqualTo("stack_db_MORE_20261230090807.sql");
    }
}
