package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileVersion;

import java.util.List;

public interface DeleteFileVersionsPort {

    /** Release their blocks first, in the same transaction. */
    void deleteFileVersions(List<FileVersion> versions);
}
