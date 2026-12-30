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

@Component
@RequiredArgsConstructor
class DirectoryCascader {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final ReleaseBlocksPort releaseBlocksPort;
    private final ExtendStatementTimeoutPort extendStatementTimeoutPort;

    // 교착을 피하려고 하위 항목을 위에서 아래로 먼저 잠근다

    void movePath(NamespaceId namespaceId, String oldPrefix, String newPrefix) {
        if (oldPrefix.equals(newPrefix)) return;
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.moveSubtree(namespaceId, oldPrefix, newPrefix);
    }

    /** 하위 항목은 폴더와 같은 {@code trashedAt}을 가져야 {@link #restore}와 {@link #purge}가 찾는다 */
    void softDelete(NamespaceId namespaceId, String directoryFullPath, LocalDateTime trashedAt) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.trashSubtree(namespaceId, directoryFullPath, trashedAt);
    }

    /** 폴더와 함께 버려진 항목만 되살린다 */
    void restore(NamespaceId namespaceId, String directoryFullPath, LocalDateTime trashedAt) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.restoreSubtree(namespaceId, directoryFullPath, trashedAt);
    }

    /** {@code rootTrashedAt}으로 같은 경로에서 나중에 버려진 다른 폴더의 하위 항목과 구분한다 */
    void purge(NamespaceId namespaceId, String directoryFullPath, LocalDateTime rootTrashedAt, UUID deletedBy) {
        extendStatementTimeoutPort.extendStatementTimeout();

        List<FileId> purged = findFilePort.lockTrashedByNamespaceIdAndPathStartingWith(namespaceId, directoryFullPath).stream()
                .filter(descendant -> descendant.getTrashedAt() == null || rootTrashedAt == null
                        || !descendant.getTrashedAt().isAfter(rootTrashedAt))
                .map(descendant -> new FileId(descendant.getId()))
                .toList();
        // purgeFiles가 버전을 지우면 블록을 찾을 수 없다
        releaseBlocksPort.releaseBlocksOfFiles(purged.stream().map(FileId::value).toList());
        saveFilePort.purgeFiles(purged, deletedBy);
    }
}
