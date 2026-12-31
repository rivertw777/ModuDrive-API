package com.moduDrive.storage.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import java.util.UUID;

public record FileId(UUID value) {

    public FileId {
        if (value == null) {
            throw new InvalidValueException("파일 id는 필수입니다");
        }
    }
}
