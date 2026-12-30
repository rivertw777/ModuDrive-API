package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record MemberPassword(String value) {

    public MemberPassword {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("비밀번호는 필수입니다");
        }
    }

    @Override
    public String toString() {
        return "MemberPassword[***]";
    }
}
