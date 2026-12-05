package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileVersion;

import java.util.List;

public interface SaveFileVersionPort {

    FileVersion saveFileVersion(FileVersion fileVersion);

    List<FileVersion> saveFileVersions(List<FileVersion> fileVersions);
}
