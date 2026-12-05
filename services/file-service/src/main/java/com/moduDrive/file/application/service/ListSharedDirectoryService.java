package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListSharedDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.ListSharedDirectoryUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
class ListSharedDirectoryService implements ListSharedDirectoryUseCase {

    private final FindFilePort findFilePort;
    private final FindFileSharePort findFileSharePort;
    private final FileFavoritePort fileFavoritePort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional(readOnly = true)
    @Override
    public List<FileView> listSharedDirectory(ListSharedDirectoryCommand command) {
        UUID callerId = command.getCallerId();
        File directory = findFilePort.findById(command.getDirectoryId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        FileAccessGuard.Access access = fileAccessGuard.requirePermission(directory, callerId, Permission.READ);

        if (!directory.isDirectory()) {
            throw new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND);
        }

        Set<UUID> favoriteIds = fileFavoritePort.favoriteFileIds(callerId);
        // Children inherit the directory's resolved role and grant.
        Role inheritedRole = access.role();
        FileShare inheritedGrant = access.grant();

        List<File> children = findFilePort
                .findByNamespaceIdAndPath(new NamespaceId(directory.getNamespaceId()), directory.fullPath())
                .stream()
                .filter(child -> !child.isRemoved())
                .toList();

        Map<UUID, FileShare> directGrants = findFileSharePort
                .findBySharedWithUserIdAndFileIdIn(callerId, children.stream().map(child -> new FileId(child.getId())).toList())
                .stream()
                .collect(Collectors.toMap(FileShare::getFileId, share -> share, (a, b) -> a));

        // Looked up once, and only if some child is reached through a real grant.
        MemberSummary owner = inheritedGrant != null || !directGrants.isEmpty()
                ? findMemberByIdPort.findMemberByIdOrUnknown(directory.getOwnerId())
                : FindMemberByIdPort.UNKNOWN_MEMBER;

        return children.stream()
                .map(child -> {
                    child.markFavorite(favoriteIds.contains(child.getId()));
                    if (child.getOwnerId().equals(callerId)) {
                        return FileView.owned(child);
                    }
                    // A direct grant wins outright, as in FileAccessGuard.access.
                    FileShare direct = directGrants.get(child.getId());
                    FileShare grant = direct != null ? direct : inheritedGrant;
                    Role role = direct != null ? direct.getRole() : inheritedRole;
                    if (grant == null) {
                        // A link-only visitor sees the files, not whose drive they came from.
                        MemberSummary unknown = FindMemberByIdPort.UNKNOWN_MEMBER;
                        return new FileView(child, role, unknown.name(), unknown.email(), null, null, null);
                    }
                    return new FileView(child, role, owner.name(), owner.email(), grant.getCreatedAt(), null, null);
                })
                .toList();
    }
}
