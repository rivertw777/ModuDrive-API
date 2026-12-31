package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.CreateDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.CreateDirectoryUseCase;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class CreateDirectoryService implements CreateDirectoryUseCase {

    private final FindNamespacePort findNamespacePort;
    private final SaveFilePort saveFilePort;
    private final TargetFolderLocker targetFolderLocker;

    @Transactional
    @Override
    public File createDirectory(CreateDirectoryCommand command) {
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(command.getCallerId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));

        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        targetFolderLocker.lock(namespaceId, command.getPath());

        File directory = File.createDirectory(
                namespaceId,
                command.getName(),
                command.getPath(),
                new FileOwnerId(command.getCallerId().value())
        );
        return saveFilePort.saveFile(directory);
    }
}
