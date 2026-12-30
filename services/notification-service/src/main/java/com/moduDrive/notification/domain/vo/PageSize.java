package com.moduDrive.notification.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record PageSize(int value) {

    private static final int MAX = 100;

    public PageSize {
        if (value < 1 || value > MAX) {
            throw new InvalidValueException("size는 1 이상 " + MAX + " 이하여야 합니다");
        }
    }
}
