package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.ReleaseBlocksPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Purges one trash root, keeping the row as a tombstone. REQUIRES_NEW so one root's failure doesn't roll back others. */
@Component
@RequiredArgsConstructor
class FilePurger {

    private final SaveFilePort saveFilePort;
    private final DirectoryCascader directoryCascader;
    private final ReleaseBlocksPort releaseBlocksPort;
    private final FindFilePort findFilePort;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void purgeRoot(File candidate, UUID deletedBy) {
        // Re-read under the lock so a file restored in the meantime is skipped.
        File root = findFilePort.lockById(new FileId(candidate.getId())).orElse(null);
        if (root == null || root.getStatus() != FileStatus.TRASHED
                || !Objects.equals(root.getTrashedAt(), candidate.getTrashedAt())) {
            return;
        }
        if (root.isDirectory()) {
            directoryCascader.purge(new NamespaceId(root.getNamespaceId()), root.fullPath(), root.getTrashedAt(), deletedBy);
        } else {
            // Before purgeFile deletes the versions. Blocks are only deleted later by the sweep.
            releaseBlocksPort.releaseBlocksOfFiles(List.of(root.getId()));
        }
        saveFilePort.purgeFile(new FileId(root.getId()), deletedBy);
    }
}
