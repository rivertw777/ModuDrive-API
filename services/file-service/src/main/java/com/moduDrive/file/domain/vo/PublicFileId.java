package com.moduDrive.file.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;

/** 잘못된 형식이 500이 아니라 틀린 값과 같은 답이 되도록 String으로 받는다 */
public record PublicFileId(String value) {

    public PublicFileId {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException("파일 id는 필수입니다");
        }
    }
}
