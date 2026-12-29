package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListFileSharesCommand;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileShare;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ListFileSharesUseCase {

    FileSharesView listFileShares(ListFileSharesCommand command);

    /** 공유를 완전히 해제하려면 모두 보여야 하므로 {@code inheritedShares}는 조상과 대상의 쌍마다 한 행을 둔다 */
    record FileSharesView(
            File file,
            List<FileShare> shares,
            List<InheritedShare> inheritedShares,
            List<File> inheritedLinkSources,
            Map<UUID, MemberSummary> memberSummaries,

            boolean hasSharedDescendant) {

        public record InheritedShare(FileShare share, File source) {}
    }
}
