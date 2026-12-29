package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileVersion;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FindFileVersionsPort {

    List<FileVersion> findByFileIdOrderByCreatedAtDesc(FileId fileId, int limit);

    Optional<FileVersion> findByUploadId(UUID uploadId);

    List<FileVersion> findAllByUploadIds(Collection<UUID> uploadIds);

    List<FileVersion> findAllByIds(Collection<UUID> versionIds);

    /** 후보일 뿐이며 정확한 대상은 {@link #findVersionsToPrune}이 정한다 */
    List<UUID> findFileIdsWithVersionsToPrune(LocalDateTime cutoff, int keep, UUID afterFileId, int limit);

    /** 현재 버전은 포함하지 않는다 */
    List<FileVersion> findVersionsToPrune(FileId fileId, LocalDateTime cutoff, int keep);
}
