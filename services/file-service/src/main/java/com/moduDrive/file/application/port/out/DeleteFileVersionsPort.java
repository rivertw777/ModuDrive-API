package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileVersion;

import java.util.List;

public interface DeleteFileVersionsPort {

    /** 같은 트랜잭션에서 블록 참조를 먼저 해제해야 한다 */
    void deleteFileVersions(List<FileVersion> versions);
}
