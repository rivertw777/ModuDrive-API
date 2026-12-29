package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListFileSharesCommand;
import com.moduDrive.file.application.port.in.usecase.ListFileSharesUseCase;
import com.moduDrive.file.application.port.in.usecase.ListFileSharesUseCase.FileSharesView.InheritedShare;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.ShareScope;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@UseCase
@RequiredArgsConstructor
class ListFileSharesService implements ListFileSharesUseCase {

    private final FindFilePort findFilePort;
    private final FindFileSharePort findFileSharePort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileAccessGuard fileAccessGuard;

    // Not @Transactional, so no DB connection is held across member-service calls.
    @Override
    public FileSharesView listFileShares(ListFileSharesCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(file, command.getCallerId());

        List<FileShare> shares = findFileSharePort.findByFileId(command.getFileId());

        List<File> inheritedLinkSources = new ArrayList<>();
        List<InheritedShare> inheritedShares = new ArrayList<>();
        List<File> ancestors = fileAccessGuard.ancestorDirectories(file);
        Map<UUID, List<FileShare>> ancestorShares = findFileSharePort
                .findByFileIdIn(ancestors.stream().map(ancestor -> new FileId(ancestor.getId())).toList())
                .stream()
                .collect(Collectors.groupingBy(FileShare::getFileId));
        for (File ancestor : ancestors) {
            if (ancestor.getAccessScope() == ShareScope.LINK) {
                inheritedLinkSources.add(ancestor);
            }
            ancestorShares.getOrDefault(ancestor.getId(), List.of())
                    .forEach(share -> inheritedShares.add(new InheritedShare(share, ancestor)));
        }

        Map<UUID, MemberSummary> memberSummaries = findMemberByIdPort.findMembersByIdsOrUnknown(
                Stream.concat(shares.stream(), inheritedShares.stream().map(InheritedShare::share))
                        .map(FileShare::getSharedWithUserId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()));

        boolean hasSharedDescendant = file.isDirectory()
                && findFileSharePort.existsBelowDirectory(new NamespaceId(file.getNamespaceId()), file.fullPath());

        return new FileSharesView(file, shares, inheritedShares, inheritedLinkSources, memberSummaries,
                hasSharedDescendant);
    }
}
