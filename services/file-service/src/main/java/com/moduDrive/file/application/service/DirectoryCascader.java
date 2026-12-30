package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.ExtendStatementTimeoutPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.ReleaseBlocksPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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

    void softDelete(File directory) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.trashSubtree(new NamespaceId(directory.getNamespaceId()), directory.fullPath(),
                directory.getTrashedAt(), new FileId(directory.getId()));
    }

    void restore(FileId rootId) {
        extendStatementTimeoutPort.extendStatementTimeout();
        saveFilePort.restoreTrashedWith(rootId);
    }

    void purge(FileId rootId, UUID deletedBy) {
        extendStatementTimeoutPort.extendStatementTimeout();

        List<FileId> purged = findFilePort.lockTrashedWith(rootId).stream()
                .map(descendant -> new FileId(descendant.getId()))
                .toList();
        // purgeFiles가 버전을 지우면 블록을 찾을 수 없다
        releaseBlocksPort.releaseBlocksOfFiles(purged.stream().map(FileId::value).toList());
        saveFilePort.purgeFiles(purged, deletedBy);
    }
}
