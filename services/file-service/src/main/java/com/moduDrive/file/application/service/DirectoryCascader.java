package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.ExtendStatementTimeoutPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.ReleaseBlocksPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Cascades a directory operation onto every row under it via the materialized {@code path}. */
@Component
@RequiredArgsConstructor
class DirectoryCascader {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final ReleaseBlocksPort releaseBlocksPort;
    private final ExtendStatementTimeoutPort extendStatementTimeoutPort;

    // Each cascade lifts the statement timeout, locks the subtree top-down, then rewrites it in one UPDATE.

    void movePath(NamespaceId namespaceId, String oldPrefix, String newPrefix) {
        if (oldPrefix.equals(newPrefix)) return;
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.moveSubtree(namespaceId, oldPrefix, newPrefix);
    }

    /** The whole cascade shares the directory's {@code trashedAt} (see {@link #purge}). */
    void softDelete(NamespaceId namespaceId, String directoryFullPath, LocalDateTime trashedAt) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.trashSubtree(namespaceId, directoryFullPath, trashedAt);
    }

    void restore(NamespaceId namespaceId, String directoryFullPath) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.restoreSubtree(namespaceId, directoryFullPath);
    }

    /** {@code rootTrashedAt} tells this directory's descendants from those of a later directory
     * trashed at the same path. */
    void purge(NamespaceId namespaceId, String directoryFullPath, LocalDateTime rootTrashedAt, UUID deletedBy) {
        extendStatementTimeoutPort.extendStatementTimeout();

        List<FileId> purged = findFilePort.lockTrashedByNamespaceIdAndPathStartingWith(namespaceId, directoryFullPath).stream()
                .filter(descendant -> descendant.getTrashedAt() == null || rootTrashedAt == null
                        || !descendant.getTrashedAt().isAfter(rootTrashedAt))
                .map(descendant -> new FileId(descendant.getId()))
                .toList();
        // Before purgeFiles deletes the versions pointing at them.
        releaseBlocksPort.releaseBlocksOfFiles(purged.stream().map(FileId::value).toList());
        saveFilePort.purgeFiles(purged, deletedBy);
    }
}
