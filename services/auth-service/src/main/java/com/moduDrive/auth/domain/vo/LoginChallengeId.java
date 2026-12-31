package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record LoginChallengeId(String value) {

    public LoginChallengeId {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("로그인 인증 id는 필수입니다");
        }
    }

    @Override
    public String toString() {
        return "LoginChallengeId[***]";
    }
}
