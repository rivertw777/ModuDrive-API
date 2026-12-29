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

        Role inheritedRole = access.role();
        FileShare inheritedGrant = access.grant();

        List<File> children = findFilePort
                .findActiveByNamespaceIdAndPath(new NamespaceId(directory.getNamespaceId()), directory.fullPath());
        Set<UUID> favoriteIds = fileFavoritePort.favoriteFileIdsAmong(
                callerId, children.stream().map(File::getId).toList());

        Map<UUID, FileShare> directGrants = findFileSharePort
                .findBySharedWithUserIdAndFileIdIn(callerId, children.stream().map(child -> new FileId(child.getId())).toList())
                .stream()
                .collect(Collectors.toMap(FileShare::getFileId, share -> share, (a, b) -> a));

        MemberSummary owner = inheritedGrant != null || !directGrants.isEmpty()
                ? findMemberByIdPort.findMemberByIdOrUnknown(directory.getOwnerId())
                : FindMemberByIdPort.UNKNOWN_MEMBER;

        return children.stream()
                .map(child -> {
                    child.markFavorite(favoriteIds.contains(child.getId()));
                    if (child.getOwnerId().equals(callerId)) {
                        return FileView.owned(child);
                    }
                    // FileAccessGuard.access처럼 직접 공유가 상속보다 우선한다
                    FileShare direct = directGrants.get(child.getId());
                    FileShare grant = direct != null ? direct : inheritedGrant;
                    Role role = direct != null ? direct.getRole() : inheritedRole;
                    if (grant == null) {
                        // 링크로만 들어온 사람에게는 누구의 드라이브인지 보여 주지 않는다
                        MemberSummary unknown = FindMemberByIdPort.UNKNOWN_MEMBER;
                        return new FileView(child, role, unknown.name(), unknown.email(), null, null, null);
                    }
                    return new FileView(child, role, owner.name(), owner.email(), grant.getCreatedAt(), null, null);
                })
                .toList();
    }
}
