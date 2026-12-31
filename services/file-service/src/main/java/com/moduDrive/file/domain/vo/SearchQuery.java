package com.moduDrive.file.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.file.domain.model.File;

public record SearchQuery(String value) {

    public SearchQuery {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("검색어는 필수입니다");
        }
        value = File.nfc(value);
    }
}
