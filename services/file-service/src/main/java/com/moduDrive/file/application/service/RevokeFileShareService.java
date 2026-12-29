package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.RevokeFileShareCommand;
import com.moduDrive.file.application.port.in.usecase.RevokeFileShareUseCase;
import com.moduDrive.file.application.port.out.DeleteFileSharePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
class RevokeFileShareService implements RevokeFileShareUseCase {

    private final FindFilePort findFilePort;
    private final FindFileSharePort findFileSharePort;
    private final DeleteFileSharePort deleteFileSharePort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional
    @Override
    public void revokeFileShare(RevokeFileShareCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(file, command.getCallerId());

        Optional<FileShare> maybeShare = findFileSharePort.findByShareId(command.getShareId());
        if (maybeShare.isEmpty()) {
            // Already gone, which is the end state we want.
            return;
        }

        // A share id from another file must not be revocable by this file's owner.
        FileShare fileShare = maybeShare
                .filter(share -> share.getFileId().equals(command.getFileId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_SHARE_NOT_FOUND));

        List<FileShare> revoked = new ArrayList<>(ancestorGrants(file, fileShare));
        revoked.add(fileShare);
        deleteFileSharePort.deleteFileShares(revoked.stream().map(share -> new FileShareId(share.getId())).toList());
    }

    /** Deleting only the direct grant would uncover the ancestors' grants, so those go too. */
    private List<FileShare> ancestorGrants(File file, FileShare revoked) {
        Map<UUID, List<FileShare>> sharesByAncestor = findFileSharePort
                .findByFileIdIn(fileAccessGuard.ancestorDirectories(file).stream()
                        .map(ancestor -> new FileId(ancestor.getId()))
                        .toList())
                .stream()
                .collect(Collectors.groupingBy(FileShare::getFileId));

        List<FileShare> grants = new ArrayList<>();
        List<FileShare> unclaimed = new ArrayList<>();
        for (List<FileShare> shares : sharesByAncestor.values()) {
            Optional<FileShare> own = shares.stream().filter(share -> hasSameGrantee(share, revoked)).findFirst();
            if (own.isPresent()) {
                grants.add(own.get());
            } else if (revoked.getSharedWithUserId() != null) {
                shares.stream().filter(share -> share.getGranteeEmail() != null).forEach(unclaimed::add);
            }
        }
        // An ancestor may still hold this member's unclaimed guest invite by email.
        if (!unclaimed.isEmpty()) {
            resolveEmail(revoked.getSharedWithUserId()).ifPresent(email -> unclaimed.stream()
                    .filter(share -> email.equals(share.getGranteeEmail()))
                    .forEach(grants::add));
        }
        return grants;
    }

    private static boolean hasSameGrantee(FileShare share, FileShare revoked) {
        if (revoked.getSharedWithUserId() != null) {
            return revoked.getSharedWithUserId().equals(share.getSharedWithUserId());
        }
        return revoked.getGranteeEmail() != null && revoked.getGranteeEmail().equals(share.getGranteeEmail());
    }

    /** A member-service failure only skips the email-based part of the sweep. */
    private Optional<String> resolveEmail(UUID memberId) {
        return Optional.ofNullable(findMemberByIdPort.findMemberByIdOrUnknown(memberId).email());
    }
}
