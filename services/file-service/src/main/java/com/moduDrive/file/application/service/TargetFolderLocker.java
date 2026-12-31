package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TargetFolderLocker {

    private final FindFilePort findFilePort;

    /** 항목을 넣는 동안 상위 폴더까지 휴지통으로 가지 않도록 커밋처럼 위에서 아래로 잠근다 */
    void lock(NamespaceId namespaceId, FilePath target) {
        if ("/".equals(target.value())) {
            return;
        }
        if (!FilePath.isCanonical(target.value())) {
            throw new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND);
        }
        String parent = "/";
        for (String name : target.value().substring(1).split("/")) {
            findFilePort.shareLockActiveByNamespaceIdAndPathAndName(namespaceId, parent, name)
                    .filter(File::isDirectory)
                    .orElseThrow(() -> new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND));
            parent = FilePath.child(parent, name);
        }
    }
}
