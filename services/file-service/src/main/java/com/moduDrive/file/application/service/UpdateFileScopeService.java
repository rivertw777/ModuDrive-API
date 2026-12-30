package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.UpdateFileScopeCommand;
import com.moduDrive.file.application.port.in.usecase.UpdateFileScopeUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class UpdateFileScopeService implements UpdateFileScopeUseCase {

    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional
    @Override
    public File updateFileScope(UpdateFileScopeCommand command) {
        File file = findFilePort.findById(command.getFileId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));
        fileAccessGuard.requireOwner(file, command.getCallerId());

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
        for (File ancestor : fileAccessGuard.ancestorDirectories(file)) {
            if (ancestor.getAccessScope() != ShareScope.LINK) {
                continue;
            }
            ancestor.disableLinkSharing();
            saveFilePort.saveFile(ancestor);
            restrictLinkedDescendants(ancestor);
            return;
        }
    }

    private void restrictLinkedDescendants(File directory) {
        saveFilePort.restrictLinkedSubtree(new NamespaceId(directory.getNamespaceId()), directory.fullPath());
    }
}
