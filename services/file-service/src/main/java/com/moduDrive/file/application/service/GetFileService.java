package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.GetFileCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.GetFileUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.vo.MemberId;
import com.moduDrive.file.domain.vo.MemberSummary;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
class GetFileService implements GetFileUseCase {

    private final FindFilePort findFilePort;
    private final FindMemberByIdPort findMemberByIdPort;
    private final FileFavoritePort fileFavoritePort;
    private final FileAccessGuard fileAccessGuard;

    // member-service를 호출하는 동안 DB 커넥션을 잡지 않도록 @Transactional을 붙이지 않는다
    @Override
    public FileView getFile(GetFileCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        FileAccessGuard.Access access = fileAccessGuard.requirePermission(
                file, command.getCallerId(), Permission.READ);

        if (file.isRemoved()) {
            throw new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED);
        }

        file.markFavorite(fileFavoritePort.isFavorite(
                new MemberId(command.getCallerId().value()), command.getFileId()));
        if (file.getOwnerId().equals(command.getCallerId().value())) {
            return FileView.owned(file);
        }

        // 링크로만 들어온 사람에게는 소유자를 보여 주지 않는다
        FileShare grant = access.grant();
        if (grant == null) {
            MemberSummary unknown = MemberSummary.UNKNOWN;
            return new FileView(file, access.role(), unknown.name(), unknown.email(), null, null, null);
        }
        MemberSummary sharedBy = findMemberByIdPort.findMemberByIdOrUnknown(file.getOwnerId());
        return new FileView(file, access.role(),
                sharedBy.name(), sharedBy.email(), grant.getCreatedAt(), null, null);
    }
}
