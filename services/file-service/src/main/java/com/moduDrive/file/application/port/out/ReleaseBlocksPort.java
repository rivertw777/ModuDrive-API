package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileVersion;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ReleaseBlocksPort {

    /** Call it before the versions are deleted, in the same transaction. */
    void releaseBlocks(List<FileVersion> versions);

    void releaseBlocksOfFiles(Collection<UUID> fileIds);
}
