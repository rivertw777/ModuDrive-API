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

/** 한 항목의 실패가 다른 항목을 롤백하지 않도록 REQUIRES_NEW를 쓴다 */
@Component
@RequiredArgsConstructor
class FilePurger {

    private final SaveFilePort saveFilePort;
    private final DirectoryCascader directoryCascader;
    private final ReleaseBlocksPort releaseBlocksPort;
    private final FindFilePort findFilePort;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void purgeRoot(File candidate, UUID deletedBy) {
        // 그사이 복원된 파일을 건너뛰도록 잠근 뒤 다시 읽는다
        File root = findFilePort.lockById(new FileId(candidate.getId())).orElse(null);
        if (root == null || root.getStatus() != FileStatus.TRASHED
                || !Objects.equals(root.getTrashedAt(), candidate.getTrashedAt())) {
            return;
        }
        if (root.isDirectory()) {
            directoryCascader.purge(new NamespaceId(root.getNamespaceId()), root.fullPath(), root.getTrashedAt(), deletedBy);
        } else {
            // purgeFile이 버전을 지우면 블록을 찾을 수 없다
            releaseBlocksPort.releaseBlocksOfFiles(List.of(root.getId()));
        }
        saveFilePort.purgeFile(new FileId(root.getId()), deletedBy);
    }
}
