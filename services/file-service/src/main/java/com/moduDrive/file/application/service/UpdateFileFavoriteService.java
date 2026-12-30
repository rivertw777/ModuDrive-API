package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.UpdateFileFavoriteCommand;
import com.moduDrive.file.application.port.in.usecase.UpdateFileFavoriteUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.vo.MemberId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class UpdateFileFavoriteService implements UpdateFileFavoriteUseCase {

    private final FindFilePort findFilePort;
    private final FileFavoritePort fileFavoritePort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional
    @Override
    public File updateFavorite(UpdateFileFavoriteCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));

        if (!file.getOwnerId().equals(command.getCallerId().value())) {
            fileAccessGuard.requirePermission(file, command.getCallerId(), Permission.READ);
        }

        MemberId userId = new MemberId(command.getCallerId().value());
        if (command.isFavorite()) {
            fileFavoritePort.favorite(userId, command.getFileId());
        } else {
            fileFavoritePort.unfavorite(userId, command.getFileId());
        }
        file.markFavorite(command.isFavorite());
        return file;
    }
}
