package com.moduDrive.auth.domain.vo;

import java.util.Locale;

public record MemberEmail(String value) {

    public String normalized() {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
