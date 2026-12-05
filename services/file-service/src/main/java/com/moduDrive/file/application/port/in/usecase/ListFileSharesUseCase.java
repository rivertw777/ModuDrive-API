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

    /** {@code inheritedShares} keeps one row per (ancestor, grantee): a full revoke needs to see every one. */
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
