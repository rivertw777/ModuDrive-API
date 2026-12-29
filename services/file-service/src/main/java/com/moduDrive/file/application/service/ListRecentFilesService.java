package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.command.ListRecentFilesCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.ListRecentFilesUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFileAccessPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileAccess;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.model.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
class ListRecentFilesService implements ListRecentFilesUseCase {

    private final FindFileAccessPort findFileAccessPort;
    private final FindFilePort findFilePort;
    private final FindNamespacePort findNamespacePort;
    private final FileFavoritePort fileFavoritePort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional(readOnly = true)
    @Override
    public List<FileView> listRecentFiles(ListRecentFilesCommand command) {
        UUID userId = command.getUserId().value();
        UUID ownNamespaceId = findNamespacePort.findByUserId(new NamespaceUserId(userId))
                .map(Namespace::getId)
                .orElse(null);

        List<FileAccess> accesses = findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, command.getLimit());
        Map<UUID, File> files = findFilePort
                .findFilesByIds(accesses.stream().map(access -> new FileId(access.getFileId())).toList())
                .stream()
                .filter(file -> !file.isRemoved() && !file.isDirectory())
                .collect(Collectors.toMap(File::getId, file -> file));
        Set<UUID> favoriteIds = fileFavoritePort.favoriteFileIdsAmong(userId, files.keySet());
        // A share may have been revoked since.
        Map<UUID, Role> roles = fileAccessGuard.effectiveRoles(
                files.values().stream().filter(file -> !file.getNamespaceId().equals(ownNamespaceId)).toList(), userId);

        return accesses.stream()
                .filter(access -> files.containsKey(access.getFileId()))
                .filter(access -> files.get(access.getFileId()).getNamespaceId().equals(ownNamespaceId)
                        || roles.containsKey(access.getFileId()))
                .map(access -> {
                    File file = files.get(access.getFileId());
                    FileView view;
                    if (file.getOwnerId().equals(userId)) {
                        view = FileView.owned(file);
                    } else {
                        file.markFavorite(favoriteIds.contains(file.getId()));
                        view = FileView.shared(file, roles.get(file.getId()));
                    }
                    return view.withAccessedAt(access.getAccessedAt());
                })
                .toList();
    }
}
