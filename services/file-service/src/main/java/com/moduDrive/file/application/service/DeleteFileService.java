package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.DeleteFileCommand;
import com.moduDrive.file.application.port.in.usecase.DeleteFileUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@UseCase
@RequiredArgsConstructor
class DeleteFileService implements DeleteFileUseCase {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final DirectoryCascader directoryCascader;
    private final FileAccessGuard fileAccessGuard;

    @Transactional
    @Override
    public void deleteFile(DeleteFileCommand command) {
        // 버전을 추가하는 커밋이 먼저 끝나도록 잠근다
        File file = findFilePort.lockById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(file, command.getCallerId());

        if (file.isRemoved()) {
            throw new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED);
        }
        // 하위 항목까지 같은 시각이어야 영구 삭제 때 함께 찾는다
        LocalDateTime trashedAt = LocalDateTime.now();
        file.softDelete(trashedAt);
        File saved = saveFilePort.saveFile(file);

        if (saved.isDirectory()) {
            directoryCascader.softDelete(new NamespaceId(saved.getNamespaceId()), saved.fullPath(), trashedAt);
        }
    }
}
