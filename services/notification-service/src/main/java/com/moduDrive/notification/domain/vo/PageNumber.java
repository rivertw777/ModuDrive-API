package com.moduDrive.notification.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record PageNumber(int value) {

    public PageNumber {
        if (value < 0) {
            throw new InvalidValueException("page는 0 이상이어야 합니다");
        }
    }
}
