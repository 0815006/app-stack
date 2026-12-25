package com.stack.auth.password;

import com.stack.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void shouldAcceptStrongPassword() {
        assertThatCode(() -> policy.validate("ValidPass1!", "2036377", "默认用户"))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectInvalidLengthsAndMissingCategories() {
        assertInvalid("Aa1!aaa", "密码长度必须为 8 到 64 位");
        assertInvalid("A".repeat(64) + "a1!", "密码长度必须为 8 到 64 位");
        assertInvalid("validpass1!", "密码必须同时包含大写字母、小写字母、数字和特殊字符");
        assertInvalid("VALIDPASS1!", "密码必须同时包含大写字母、小写字母、数字和特殊字符");
        assertInvalid("ValidPass!", "密码必须同时包含大写字母、小写字母、数字和特殊字符");
        assertInvalid("ValidPass1", "密码必须同时包含大写字母、小写字母、数字和特殊字符");
    }

    @Test
    void shouldRejectWhitespaceUnicodeAndIdentityValues() {
        assertInvalid(" ValidPass1!", "密码只能包含可打印 ASCII 字符且不能包含空格");
        assertInvalid("ValidPass1! ", "密码只能包含可打印 ASCII 字符且不能包含空格");
        assertInvalid("Valid密码1!", "密码只能包含可打印 ASCII 字符且不能包含空格");
        assertInvalid("2036377", "密码不能与员工号或姓名相同");
        assertInvalid("默认用户Aa1!", "密码不能与员工号或姓名相同");
        assertInvalid("", "密码长度必须为 8 到 64 位");
    }

    @Test
    void shouldEncodeWithRandomSaltAndVerify() {
        PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();
        String first = encoder.encode("ValidPass1!");
        String second = encoder.encode("ValidPass1!");

        assertThat(first).startsWith("$argon2id$");
        assertThat(second).isNotEqualTo(first);
        assertThat(encoder.matches("ValidPass1!", first)).isTrue();
        assertThat(encoder.matches("ValidPass2!", first)).isFalse();
    }

    private void assertInvalid(String password, String message) {
        assertThatThrownBy(() -> policy.validate(password, "2036377", "默认用户"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(message);
    }
}
