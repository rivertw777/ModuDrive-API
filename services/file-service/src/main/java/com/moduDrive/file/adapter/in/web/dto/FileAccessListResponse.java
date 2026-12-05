package com.moduDrive.file.adapter.in.web.dto;

import com.moduDrive.file.application.port.in.usecase.ListFileSharesUseCase.FileSharesView;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record FileAccessListResponse(
        UUID fileId,
        UUID ownerId,
        ShareScope scope,
        /** Direct rows first, then inherited rows root-most first. The client relies on this order. */
        List<FileShareResponse> shares,

        List<InheritedLinkResponse> inheritedLinks,

        boolean hasSharedDescendant,

        boolean directory
) {

    public record InheritedLinkResponse(UUID fileId, String name, Role role) {}

    private static MemberSummary display(FileSharesView view, FileShare share) {
        UUID memberId = share.getSharedWithUserId();
        if (memberId == null) {
            return new MemberSummary(null, share.getGranteeEmail());
        }
        return view.memberSummaries().getOrDefault(memberId, FindMemberByIdPort.UNKNOWN_MEMBER);
    }

    public static FileAccessListResponse from(FileSharesView view) {
        List<FileShareResponse> shares = new ArrayList<>();

        for (var share : view.shares()) {
            var display = display(view, share);
            shares.add(FileShareResponse.from(share, display.email(), display.name()));
        }

        for (var inherited : view.inheritedShares()) {
            var display = display(view, inherited.share());
            shares.add(FileShareResponse.inherited(inherited.share(), display.email(), display.name(),
                    inherited.source().getId(), inherited.source().getName()));
        }

        List<InheritedLinkResponse> inheritedLinks = view.inheritedLinkSources().stream()
                .map(source -> new InheritedLinkResponse(source.getId(), source.getName(), source.getLinkRole()))
                .toList();

        return new FileAccessListResponse(
                view.file().getId(),
                view.file().getOwnerId(),
                view.file().getAccessScope(),
                shares,
                inheritedLinks,
                view.hasSharedDescendant(),
                view.file().isDirectory()
        );
    }
}
