package com.moduDrive.file.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import java.util.UUID;

public record MemberId(UUID value) {

    public MemberId {
        if (value == null) {
            throw new InvalidValueException("회원 id는 필수입니다");
        }
    }
}
