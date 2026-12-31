package com.moduDrive.mail.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record Email(String value) {

    public Email {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("이메일은 필수입니다");
        }
    }
}
