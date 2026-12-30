package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import java.util.Locale;

public record MemberEmail(String value) {

    public MemberEmail {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("이메일은 필수입니다");
        }
    }

    public String normalized() {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
