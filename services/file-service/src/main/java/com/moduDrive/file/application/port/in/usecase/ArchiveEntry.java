package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.domain.model.FileVersion;

/** 폴더 항목은 경로가 {@code /}로 끝나고 version이 없다 */
public record ArchiveEntry(String path, FileVersion version) {

    public boolean isDirectory() {
        return version == null;
    }
}
