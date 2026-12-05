package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.domain.model.FileVersion;

/** A directory entry ends in {@code /} and has no version, so empty folders still show up. */
public record ArchiveEntry(String path, FileVersion version) {

    public boolean isDirectory() {
        return version == null;
    }
}
