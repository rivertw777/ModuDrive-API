package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.RestoreFileCommand;
import com.moduDrive.file.application.port.in.usecase.RestoreFileUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class RestoreFileService implements RestoreFileUseCase {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final DirectoryCascader directoryCascader;
    private final FileAccessGuard fileAccessGuard;
    private final FavoriteEnricher favoriteEnricher;

    @Transactional
    @Override
    public File restoreFile(RestoreFileCommand command) {
        // 동시에 진행 중인 영구 삭제가 먼저 끝나도록 잠근다
        File file = findFilePort.lockById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(file, command.getCallerId());

        if (file.getStatus() == FileStatus.DELETED) {
            throw new BusinessException(FileExceptionCase.FILE_NOT_FOUND);
        }
        if (file.getStatus() != FileStatus.TRASHED) {
            throw new BusinessException(FileExceptionCase.FILE_NOT_DELETED);
        }
        fileAccessGuard.requireTrashRoot(file);
        if (!isParentActive(file)) {
            throw new BusinessException(FileExceptionCase.PARENT_NOT_FOUND);
        }

        file.restore();
        File saved = saveFilePort.saveFile(file);

        if (saved.isDirectory()) {
            directoryCascader.restore(new FileId(saved.getId()));
        }

        return favoriteEnricher.withFavorite(command.getCallerId(), saved);
    }

    private boolean isParentActive(File file) {
        return "/".equals(file.getPath()) || fileAccessGuard.ancestorDirectories(file).stream()
                .anyMatch(ancestor -> ancestor.fullPath().equals(file.getPath()));
    }
}
