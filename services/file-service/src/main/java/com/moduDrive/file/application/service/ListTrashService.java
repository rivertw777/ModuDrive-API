package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListTrashCommand;
import com.moduDrive.file.application.port.in.usecase.ListTrashUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@UseCase
@RequiredArgsConstructor
class ListTrashService implements ListTrashUseCase {

    private final FindNamespacePort findNamespacePort;
    private final FindFilePort findFilePort;
    private final TrashRoots trashRoots;
    private final FavoriteEnricher favoriteEnricher;

    @Transactional(readOnly = true)
    @Override
    public List<File> listTrash(ListTrashCommand command) {
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(command.getCallerId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));

        List<File> trashed = findFilePort.findTrashedNotPurged(new NamespaceId(namespace.getId()));
        return favoriteEnricher.withFavorites(command.getCallerId(), trashRoots.rootsAmong(trashed));
    }
}
