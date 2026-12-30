package com.moduDrive.file.domain.vo;

public record PageLimit(int value) {

    private static final int DEFAULT = 100;
    private static final int MAX = 200;

    public PageLimit {
        value = value <= 0 ? DEFAULT : Math.min(value, MAX);
    }
}
