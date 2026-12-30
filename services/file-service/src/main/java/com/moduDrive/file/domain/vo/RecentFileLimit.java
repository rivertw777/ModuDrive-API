package com.moduDrive.file.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record RecentFileLimit(int value) {

    private static final int MAX = 100;

    public RecentFileLimit {
        if (value < 1 || value > MAX) {
            throw new InvalidValueException("limit은 1 이상 " + MAX + " 이하여야 합니다");
        }
    }
}
