package com.moduDrive.file.domain.vo;

import com.moduDrive.file.domain.model.File;

/** 틀린 이름 하나가 묶음 커밋 전체를 실패시키지 않도록 {@code FileName}과 달리 검사하지 않는다 */
public record UploadName(String value) {

    public UploadName {
        value = File.nfc(value);
    }
}
