package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileVersion;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ReleaseBlocksPort {

    /** 버전을 지우기 전에 같은 트랜잭션에서 호출해야 한다 */
    void releaseBlocks(List<FileVersion> versions);

    void releaseBlocksOfFiles(Collection<UUID> fileIds);
}
