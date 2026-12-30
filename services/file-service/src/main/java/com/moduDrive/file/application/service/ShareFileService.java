package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ShareFileCommand;
import com.moduDrive.file.application.port.in.usecase.ShareFileUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByEmailPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.PublishMailEventPort;
import com.moduDrive.file.application.port.out.PublishNotificationEventPort;
import com.moduDrive.file.application.port.out.SaveFileSharePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileCategory;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeId;
import com.moduDrive.file.domain.model.FileShare.FileShareOwnerId;
import com.moduDrive.file.domain.vo.MemberSummary;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

@UseCase
@RequiredArgsConstructor
class ShareFileService implements ShareFileUseCase {

    private final FindFilePort findFilePort;
    private final FindFileSharePort findFileSharePort;
    private final SaveFileSharePort saveFileSharePort;
    private final FindMemberByEmailPort findMemberByEmailPort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileAccessGuard fileAccessGuard;
    private final PublishMailEventPort publishMailEventPort;
    private final PublishNotificationEventPort publishNotificationEventPort;
    private final TransactionTemplate transactionTemplate;

    // member-service를 호출하는 동안 DB 커넥션을 잡지 않도록 DB 쓰기만 트랜잭션으로 묶는다
    @Override
    public Optional<FileShare> shareFile(ShareFileCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireActiveOwner(file, command.getCallerId());

        Optional<UUID> granteeId = findMemberByEmailPort.findMemberIdByEmail(command.getEmail().value());
        if (granteeId.isPresent() && granteeId.get().equals(command.getCallerId().value())) {
            throw new BusinessException(FileExceptionCase.FILE_SHARE_SELF_NOT_ALLOWED);
        }
        MemberSummary granter = findMemberByIdPort.findMemberByIdOrUnknown(command.getCallerId().value());

        return transactionTemplate.execute(status -> {
            if (granteeId.isEmpty()) {
                inviteGuest(file, command, granter);
                return Optional.<FileShare>empty();
            }
            return Optional.of(shareWithMember(file, command, granteeId.get(), granter));
        });
    }

    private FileShare shareWithMember(File file, ShareFileCommand command, UUID granteeId, MemberSummary granter) {
        if (findFileSharePort.existsByFileIdAndGranteeId(command.getFileId(), granteeId)) {
            throw new BusinessException(FileExceptionCase.FILE_SHARE_ALREADY_EXISTS);
        }

        FileShare fileShare = FileShare.create(
                command.getFileId(),
                new FileShareOwnerId(command.getCallerId().value()),
                new FileShareGranteeId(granteeId),
                command.getRole()
        );
        FileShare saved = saveFileSharePort.saveFileShare(fileShare);
        publishInvite(file, saved, command, granter, saved.getGranteeId(), null);
        return saved;
    }

    private void inviteGuest(File file, ShareFileCommand command, MemberSummary granter) {
        if (findFileSharePort.existsByFileIdAndGranteeEmail(command.getFileId(), command.getEmail().value())) {
            throw new BusinessException(FileExceptionCase.FILE_SHARE_ALREADY_EXISTS);
        }

        FileShare pending = FileShare.createPending(
                command.getFileId(),
                new FileShareOwnerId(command.getCallerId().value()),
                new FileShareGranteeEmail(command.getEmail().value()),
                command.getRole()
        );
        FileShare saved = saveFileSharePort.saveFileShare(pending);

        publishInvite(file, saved, command, granter, null, saved.getToken());
    }

    /** 메일과 알림이 공유 행과 함께 커밋되도록 아웃박스로 보낸다 */
    private void publishInvite(File file, FileShare saved, ShareFileCommand command, MemberSummary granter,
                               UUID granteeId, UUID inviteToken) {
        publishMailEventPort.publishShareInviteRequested(
                command.getFileId(), command.getEmail().value(), file.getName(), file.isDirectory(),
                FileCategory.of(file.getName()).name(), granter.name(), granter.email(),
                command.getMessage(), inviteToken);
        if (granteeId != null) {
            publishNotificationEventPort.publishFileShared(
                    command.getFileId(), new FileShareGranteeId(granteeId), file.getName(), saved.getRole().name(),
                    file.isDirectory(), granter.name(), granter.email());
        }
    }
}
