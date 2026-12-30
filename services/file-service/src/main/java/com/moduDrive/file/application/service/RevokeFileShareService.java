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
import org.springframework.transaction.support.TransactionTemplate;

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
    private final TransactionTemplate transactionTemplate;

    // member-service를 호출하는 동안 DB 커넥션을 잡지 않도록 DB 쓰기만 트랜잭션으로 묶는다
    @Override
    public void revokeFileShare(RevokeFileShareCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireActiveOwner(file, command.getCallerId());

        Optional<FileShare> maybeShare = findFileSharePort.findByShareId(command.getShareId());
        if (maybeShare.isEmpty()) {
            // 이미 해제된 공유는 원하는 상태이므로 성공으로 본다
            return;
        }

        // 다른 파일의 공유 id로 해제할 수 없게 한다
        FileShare fileShare = maybeShare
                .filter(share -> share.getFileId().equals(command.getFileId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_SHARE_NOT_FOUND));

        List<FileShare> revoked = new ArrayList<>(ancestorGrants(file, fileShare));
        revoked.add(fileShare);
        List<FileShareId> revokedIds = revoked.stream().map(share -> new FileShareId(share.getId())).toList();
        transactionTemplate.executeWithoutResult(status -> deleteFileSharePort.deleteFileShares(revokedIds));
    }

    /** 직접 공유만 지우면 조상의 공유가 드러나므로 함께 지운다 */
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
            } else if (revoked.getGranteeId() != null) {
                shares.stream().filter(share -> share.getGranteeEmail() != null).forEach(unclaimed::add);
            }
        }
        // 조상에는 아직 이메일로만 남은 초대가 있을 수 있다
        if (!unclaimed.isEmpty()) {
            resolveEmail(revoked.getGranteeId()).ifPresent(email -> unclaimed.stream()
                    .filter(share -> email.equals(share.getGranteeEmail()))
                    .forEach(grants::add));
        }
        return grants;
    }

    private static boolean hasSameGrantee(FileShare share, FileShare revoked) {
        if (revoked.getGranteeId() != null) {
            return revoked.getGranteeId().equals(share.getGranteeId());
        }
        return revoked.getGranteeEmail() != null && revoked.getGranteeEmail().equals(share.getGranteeEmail());
    }

    /** member-service가 실패하면 이메일로 찾는 정리만 건너뛴다 */
    private Optional<String> resolveEmail(UUID memberId) {
        return Optional.ofNullable(findMemberByIdPort.findMemberByIdOrUnknown(memberId).email());
    }
}
