package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record DeviceId(String value) {

    public DeviceId {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("기기 id는 필수입니다");
        }
    }

    @Override
    public String toString() {
        return "DeviceId[***]";
    }
}
