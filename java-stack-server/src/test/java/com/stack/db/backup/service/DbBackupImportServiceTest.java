package com.stack.db.backup.service;

import com.stack.config.DbToolsProperties;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeResponse;
import com.stack.db.backup.dto.DbBackupDtos.AnalyzeTable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DbBackupImportServiceTest {

    @Test
    void shouldAnalyzeCreatedTablesAndRowsFromMultiRowInserts() {
        String sql = """
                CREATE TABLE users (id BIGINT, name VARCHAR(20));
                INSERT INTO `users` VALUES (1, 'a,b'), (2, 'c(d)');
                CREATE TABLE logs (id BIGINT);
                INSERT INTO logs VALUES (1), (2), (3);
                INSERT INTO archive_logs VALUES (9);
                """;
        MockMultipartFile file = new MockMultipartFile("files", "stack_db_PART.sql", "application/sql",
                sql.getBytes(StandardCharsets.UTF_8));
        DbBackupImportService service = new DbBackupImportService(null, null, null, null, null, new DbToolsProperties());

        AnalyzeResponse result = service.analyze(List.of(file));

        assertThat(result.totalInserts()).isEqualTo(3);
        assertThat(result.totalRows()).isEqualTo(6);
        assertThat(result.files()).singleElement().satisfies(item -> {
            assertThat(item.rowCount()).isEqualTo(6);
            assertThat(item.tables()).containsExactly(
                    new AnalyzeTable("users", 2, true),
                    new AnalyzeTable("logs", 3, true),
                    new AnalyzeTable("archive_logs", 1, false));
        });
    }
}
