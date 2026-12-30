package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.command.ListSharedWithMeCommand;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.ListSharedWithMeUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileShare;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
class ListSharedWithMeService implements ListSharedWithMeUseCase {

    private final FindFileSharePort findFileSharePort;
    private final FindFilePort findFilePort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileFavoritePort fileFavoritePort;

    // member-service를 호출하는 동안 DB 커넥션을 잡지 않도록 @Transactional을 붙이지 않는다
    @Override
    public CursorPage<FileView> listSharedWithMe(ListSharedWithMeCommand command) {
        CursorPage<FileShare> page = findFileSharePort.findSharedWithUserPage(
                command.getSharedWithUserId(), command.getCursor(), command.getLimit());
        List<FileShare> shares = page.content();
        Map<UUID, File> files = findFilePort
                .findFilesByIds(shares.stream().map(share -> new FileId(share.getFileId())).toList())
                .stream()
                .filter(file -> !file.isRemoved())
                .collect(Collectors.toMap(File::getId, file -> file));
        Map<UUID, MemberSummary> owners = findMemberByIdPort.findMembersByIdsOrUnknown(
                files.values().stream().map(File::getOwnerId).collect(Collectors.toSet()));
        Set<UUID> favoriteIds = fileFavoritePort.favoriteFileIdsAmong(
                command.getSharedWithUserId(), files.keySet());

        // 다른 공유 폴더 안에 있어도 직접 공유된 항목은 모두 보여 준다
        List<FileView> views = shares.stream()
                .filter(share -> files.containsKey(share.getFileId()))
                .map(share -> {
                    File file = files.get(share.getFileId());
                    file.markFavorite(favoriteIds.contains(file.getId()));
                    MemberSummary sharedBy = owners.get(file.getOwnerId());
                    return new FileView(file, share.getRole(), sharedBy.name(), sharedBy.email(),
                            share.getCreatedAt(), null, null);
                })
                .toList();
        return new CursorPage<>(views, page.nextCursor());
    }
}
