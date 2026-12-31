package com.moduDrive.notification.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import java.util.UUID;

public record CallerId(UUID value) {

    public CallerId {
        if (value == null) {
            throw new InvalidValueException("회원 id는 필수입니다");
        }
    }
}
