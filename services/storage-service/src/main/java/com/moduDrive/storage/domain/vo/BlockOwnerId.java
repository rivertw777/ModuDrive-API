package com.moduDrive.storage.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import java.util.UUID;

public record BlockOwnerId(UUID value) {

    public BlockOwnerId {
        if (value == null) {
            throw new InvalidValueException("블록 소유자 id는 필수입니다");
        }
    }
}
