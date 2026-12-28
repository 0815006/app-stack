package com.stack.db.secret;

import com.stack.config.DbToolsProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DbSecretCipherTest {

    @Test
    void shouldEncryptWithRandomIvAndDecrypt() {
        DbToolsProperties properties = new DbToolsProperties();
        properties.setSecretKey("test-only-key");
        DbSecretCipher cipher = new DbSecretCipher(new DbSecretKeyProvider(properties));

        String first = cipher.encrypt("RootPass#01");
        String second = cipher.encrypt("RootPass#01");

        assertThat(first).isNotEqualTo(second);
        assertThat(first).doesNotContain("RootPass#01");
        assertThat(cipher.decrypt(first)).isEqualTo("RootPass#01");
        assertThat(cipher.decrypt(second)).isEqualTo("RootPass#01");
    }

    @Test
    void shouldRejectTamperedCipherText() {
        DbToolsProperties properties = new DbToolsProperties();
        properties.setSecretKey("test-only-key");
        DbSecretCipher cipher = new DbSecretCipher(new DbSecretKeyProvider(properties));
        String encrypted = cipher.encrypt("RootPass#01");
        char last = encrypted.charAt(encrypted.length() - 2);
        String tampered = encrypted.substring(0, encrypted.length() - 2)
                + (last == 'A' ? 'B' : 'A') + encrypted.charAt(encrypted.length() - 1);

        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(RuntimeException.class);
    }
}
