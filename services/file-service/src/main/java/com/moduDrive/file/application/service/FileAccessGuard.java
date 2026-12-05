package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** The owner holds every permission. A directory's share is inherited at check time, not copied to children. */
@Component
@RequiredArgsConstructor
class FileAccessGuard {

    private final FindFileSharePort findFileSharePort;
    private final FindFilePort findFilePort;

    Role effectiveRole(File file, UUID callerId) {
        if (isOwner(file, callerId)) {
            return null;
        }
        return access(file, callerId).role();
    }

    void requireOwner(File file, UUID callerId) {
        if (!isOwner(file, callerId)) {
            throw accessDenied(file);
        }
    }

    /** Returns what the check resolved, so callers showing the grant don't resolve it again. */
    Access requirePermission(File file, UUID callerId, Permission required) {
        if (isOwner(file, callerId)) {
            return Access.NONE;
        }

        if (file.isRemoved()) {
            throw accessDenied(file);
        }
        Access access = access(file, callerId);
        if (access.role() == null || !access.role().permissions().contains(required)) {
            throw accessDenied(file);
        }
        return access;
    }

    private static BusinessException accessDenied(File file) {
        return new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED, Map.of("isDirectory", file.isDirectory()));
    }

    /** {@code grant} is null when the role comes from a LINK scope. */
    record Access(Role role, FileShare grant) {
        static final Access NONE = new Access(null, null);
    }

    /** A direct grant wins outright, then the nearest ancestor's, then a LINK scope. Two queries at any depth. */
    Access access(File file, UUID callerId) {
        if (callerId == null) {
            return Access.NONE;
        }
        List<File> ancestors = ancestorDirectories(file);
        List<FileId> onPath = new ArrayList<>();
        onPath.add(new FileId(file.getId()));
        ancestors.forEach(ancestor -> onPath.add(new FileId(ancestor.getId())));
        Map<UUID, FileShare> grants = findFileSharePort.findBySharedWithUserIdAndFileIdIn(callerId, onPath).stream()
                .collect(Collectors.toMap(FileShare::getFileId, share -> share, (a, b) -> a));

        // Walk backwards so the first hit is the nearest ancestor.
        FileShare grant = grants.get(file.getId());
        for (int i = ancestors.size() - 1; grant == null && i >= 0; i--) {
            grant = grants.get(ancestors.get(i).getId());
        }
        if (grant != null) {
            return new Access(grant.getRole(), grant);
        }
        return new Access(linkRoleFallback(file, ancestors), null);
    }

    /** Shared with {@code PublicFileResolver} so both routes agree on "anyone with the link". */
    Role linkRoleFallback(File file, List<File> ancestors) {
        if (file.getAccessScope() == ShareScope.LINK) {
            return file.getLinkRole();
        }
        for (File ancestor : ancestors) {
            if (ancestor.getAccessScope() == ShareScope.LINK) {
                return ancestor.getLinkRole();
            }
        }
        return null;
    }

    List<File> ancestorDirectories(File file) {
        return findFilePort.findActiveAncestorDirectories(new NamespaceId(file.getNamespaceId()), file.getPath());
    }

    private boolean isOwner(File file, UUID callerId) {
        return callerId != null && callerId.equals(file.getOwnerId());
    }
}
