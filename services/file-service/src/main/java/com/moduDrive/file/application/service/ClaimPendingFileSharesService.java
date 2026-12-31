package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.command.ClaimPendingFileSharesCommand;
import com.moduDrive.file.application.port.in.usecase.ClaimPendingFileSharesUseCase;
import com.moduDrive.file.application.port.out.DeleteFileSharePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByEmailPort;
import com.moduDrive.file.application.port.out.SaveFileSharePort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@UseCase
@RequiredArgsConstructor
class ClaimPendingFileSharesService implements ClaimPendingFileSharesUseCase {

    private final FindFileSharePort findFileSharePort;
    private final SaveFileSharePort saveFileSharePort;
    private final DeleteFileSharePort deleteFileSharePort;
    private final FindMemberByEmailPort findMemberByEmailPort;

    @Transactional
    @Override
    public void claimPendingFileShares(ClaimPendingFileSharesCommand command) {
        // 이벤트의 이메일을 그대로 믿지 않고 member-service에 확인한다
        if (!ownsEmail(command.getMemberId().value(), command.getGranteeEmail().value())) {
            log.warn("Rejected claim: memberId={} does not currently own the grantee email",
                    command.getMemberId().value());
            return;
        }

        List<FileShare> pending = findFileSharePort.findPendingByGranteeEmail(command.getGranteeEmail().value());
        Set<UUID> alreadyGranted = findFileSharePort.findByGranteeIdAndFileIdIn(command.getMemberId().value(),
                        pending.stream().map(share -> new FileId(share.getFileId())).toList())
                .stream()
                .map(FileShare::getFileId)
                .collect(Collectors.toSet());
        List<FileShareId> duplicates = new ArrayList<>();
        for (FileShare share : pending) {
            if (alreadyGranted.contains(share.getFileId())) {
                // 초대를 남겨 두면 공유를 해제한 뒤에도 토큰이 살아 있다
                log.warn("Deleting pending share {}: member {} already has a grant on this file",
                        share.getId(), command.getMemberId().value());
                duplicates.add(new FileShareId(share.getId()));
                continue;
            }
            share.claim(command.getMemberId().value());
            saveFileSharePort.saveFileShare(share);
        }
        deleteFileSharePort.deleteFileShares(duplicates);
    }

    private boolean ownsEmail(UUID memberId, String email) {
        return findMemberByEmailPort.findMemberIdByEmail(email)
                .filter(memberId::equals)
                .isPresent();
    }
}
