package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.UpdateFileScopeCommand;
import com.moduDrive.file.application.port.in.usecase.UpdateFileScopeUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@UseCase
@RequiredArgsConstructor
class UpdateFileScopeService implements UpdateFileScopeUseCase {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final FileAccessGuard fileAccessGuard;
    private final TransactionTemplate transactionTemplate;

    // 잠그기 전에 트랜잭션 안에서 읽으면 잠근 뒤에도 영속성 컨텍스트의 옛 값이 나오므로 밖에서 읽는다
    @Override
    public File updateFileScope(UpdateFileScopeCommand command) {
        File seen = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(seen, command.getCallerId());
        List<File> ancestors = command.getScope() == ShareScope.LINK
                ? List.of() : fileAccessGuard.ancestorDirectories(seen);

        return transactionTemplate.execute(status -> {
            // 링크가 꺼진 중간 폴더의 이동이나 이름 변경과도 교착되지 않도록 조상을 모두 위에서 아래로 잠근다
            ancestors.forEach(ancestor -> findFilePort.lockById(new FileId(ancestor.getId())));
            File file = findFilePort.lockById(command.getFileId())
                    .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
            return updateLocked(file, command);
        });
    }

    private File updateLocked(File file, UpdateFileScopeCommand command) {
        // 링크가 켜진 조상도 휴지통에 있으면 끄지 못해, 복원할 때 다시 공개된다
        if (file.isRemoved()) {
            throw new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED);
        }

        if (command.getScope() == ShareScope.LINK) {
            // 편집 링크 요청은 조용히 낮추지 않고 거절한다
            if (command.getRole() != Role.VIEWER) {
                throw new BusinessException(FileExceptionCase.INVALID_LINK_ROLE);
            }
            file.enableLinkSharing();
        } else {
            boolean wasLinkShared = file.getAccessScope() == ShareScope.LINK;
            file.disableLinkSharing();
            // 제한된 폴더 아래에 공개 링크가 남지 않게 하며 이메일 초대는 그대로 둔다
            if (file.isDirectory() && wasLinkShared) {
                restrictLinkedDescendants(file);
            }
            // 이미 RESTRICTED여도 조상이 LINK면 계속 공개된다
            restrictLinkedAncestors(file);
        }

        return saveFilePort.saveFile(file);
    }

    /** 가장 위의 LINK 조상만 하위까지 제한하면 나머지도 포함된다 */
    private void restrictLinkedAncestors(File file) {
        fileAccessGuard.ancestorDirectories(file).stream()
                .filter(ancestor -> ancestor.getAccessScope() == ShareScope.LINK)
                .findFirst()
                .ifPresent(ancestor -> {
                    ancestor.disableLinkSharing();
                    saveFilePort.saveFile(ancestor);
                    restrictLinkedDescendants(ancestor);
                });
    }

    private void restrictLinkedDescendants(File directory) {
        saveFilePort.restrictLinkedSubtree(new NamespaceId(directory.getNamespaceId()), directory.fullPath());
    }
}
