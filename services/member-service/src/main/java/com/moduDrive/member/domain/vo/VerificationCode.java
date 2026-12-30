package com.moduDrive.member.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record VerificationCode(String value) {

    public VerificationCode {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("인증 코드는 필수입니다");
        }
    }

    @Override
    public String toString() {
        return "VerificationCode[***]";
    }
}
