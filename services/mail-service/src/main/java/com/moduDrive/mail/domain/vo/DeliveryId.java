package com.moduDrive.mail.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

public record DeliveryId(String value) {

    public DeliveryId {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("발송 id는 필수입니다");
        }
    }
}
