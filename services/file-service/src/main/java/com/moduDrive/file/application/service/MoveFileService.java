package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.MoveFileCommand;
import com.moduDrive.file.application.port.in.usecase.MoveFileUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class MoveFileService implements MoveFileUseCase {

    private final FindNamespacePort findNamespacePort;
    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final DirectoryCascader directoryCascader;
    private final FileAccessGuard fileAccessGuard;
    private final FavoriteEnricher favoriteEnricher;
    private final TargetFolderLocker targetFolderLocker;

    @Transactional
    @Override
    public File moveFile(MoveFileCommand command) {
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(command.getCallerId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));
        // 대상 폴더가 파일의 상위 폴더일 수 있어 파일보다 먼저 잠근다
        targetFolderLocker.lock(new NamespaceId(namespace.getId()), command.getPath());

        // 동시에 휴지통으로 가지 않도록 잠근다
        File file = findFilePort.lockById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireActiveOwner(file, command.getCallerId());

        String oldFullPath = file.fullPath();
        if (!file.canMoveTo(command.getPath())) {
            throw new BusinessException(FileExceptionCase.INVALID_MOVE_TARGET);
        }

        file.move(command.getPath());
        File saved = saveFilePort.saveFile(file);

        if (saved.isDirectory()) {
            directoryCascader.movePath(new NamespaceId(saved.getNamespaceId()), oldFullPath, saved.fullPath());
        }

        return favoriteEnricher.withFavorite(command.getCallerId(), saved);
    }
}
