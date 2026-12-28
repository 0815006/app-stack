package com.stack.db.backup;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;

class SqlScriptSplitterTest {

    @Test
    void shouldKeepSemicolonInsideQuotedText() throws Exception {
        var statements = SqlScriptSplitter.splitAll(new StringReader("INSERT INTO t VALUES ('a;b');SELECT 1;"));

        assertThat(statements).containsExactly("INSERT INTO t VALUES ('a;b')", "SELECT 1");
    }

    @Test
    void shouldDetectDangerousStatements() {
        assertThat(SqlScriptSplitter.dangerousReason("DROP TABLE t")).contains("DROP");
        assertThat(SqlScriptSplitter.dangerousReason("TRUNCATE TABLE t")).contains("TRUNCATE");
        assertThat(SqlScriptSplitter.dangerousReason("DELETE FROM t")).contains("DELETE");
        assertThat(SqlScriptSplitter.dangerousReason("UPDATE t SET a = 1")).contains("UPDATE");
        assertThat(SqlScriptSplitter.dangerousReason("DELETE FROM t WHERE id = 1")).isNull();
    }
}
