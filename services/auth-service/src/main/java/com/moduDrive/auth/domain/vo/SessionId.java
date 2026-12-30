package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record SessionId(String value) {

    public SessionId {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("세션 id는 필수입니다");
        }
    }

    // 세션 id가 로그에 남지 않게 한다
    @Override
    public String toString() {
        return "SessionId[***]";
    }
}
