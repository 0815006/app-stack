package com.stack.auth.password;

import com.stack.common.BusinessException;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 用户密码强度规则。密码不进行 trim，原值直接参与校验和编码。
 */
@Component
public class PasswordPolicy {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 64;

    public void validate(String password, String empNo, String name) {
        if (password == null) {
            throw invalidLength();
        }
        String normalized = password.toLowerCase(Locale.ROOT);
        String normalizedEmpNo = empNo == null ? "" : empNo.toLowerCase(Locale.ROOT);
        String normalizedName = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if ((!normalizedEmpNo.isBlank() && normalized.contains(normalizedEmpNo))
                || (!normalizedName.isBlank() && normalized.contains(normalizedName))) {
            throw new BusinessException(40002, "密码不能与员工号或姓名相同");
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw invalidLength();
        }
        if (!password.chars().allMatch(value -> value >= 33 && value <= 126)) {
            throw new BusinessException(40002, "密码只能包含可打印 ASCII 字符且不能包含空格");
        }
        if (!hasLowercase(password) || !hasUppercase(password)
                || !hasDigit(password) || !hasSpecial(password)) {
            throw new BusinessException(40002, "密码必须同时包含大写字母、小写字母、数字和特殊字符");
        }
    }

    private boolean hasLowercase(String password) {
        return password.chars().anyMatch(value -> value >= 'a' && value <= 'z');
    }

    private boolean hasUppercase(String password) {
        return password.chars().anyMatch(value -> value >= 'A' && value <= 'Z');
    }

    private boolean hasDigit(String password) {
        return password.chars().anyMatch(value -> value >= '0' && value <= '9');
    }

    private boolean hasSpecial(String password) {
        return password.chars().anyMatch(value -> !(value >= 'a' && value <= 'z')
                && !(value >= 'A' && value <= 'Z')
                && !(value >= '0' && value <= '9'));
    }

    private BusinessException invalidLength() {
        return new BusinessException(40002, "密码长度必须为 8 到 64 位");
    }
}
