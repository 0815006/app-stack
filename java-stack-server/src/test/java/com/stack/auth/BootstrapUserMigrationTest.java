package com.stack.auth;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class BootstrapUserMigrationTest {

    @Test
    void shouldInitializeFixedEmployeeWithOnlyArgon2idHash() throws IOException {
        String sql;
        try (InputStream input = getClass().getResourceAsStream("/db/migration/V3__bootstrap_default_user.sql")) {
            assertThat(input).isNotNull();
            sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(sql).contains("'bootstrap_user_2036377'");
        assertThat(sql).contains("'2036377'");
        assertThat(sql).contains("'默认用户'");
        assertThat(sql).contains("'ACTIVE'");
        assertThat(sql).contains("password_hash");
        assertThat(sql).doesNotContainIgnoringCase("DEFAULT_PASSWORD");
        assertThat(Pattern.compile("\\$argon2id\\$v=19\\$m=65536,t=3,p=1\\$[A-Za-z0-9+/=]+\\$[A-Za-z0-9+/=]+")
                .matcher(sql).find()).isTrue();
    }
}
