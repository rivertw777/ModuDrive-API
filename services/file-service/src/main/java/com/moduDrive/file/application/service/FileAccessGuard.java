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

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The owner holds every permission. A directory's share is inherited at check time, not copied to children. */
@Component
@RequiredArgsConstructor
class FileAccessGuard {

    private final FindFileSharePort findFileSharePort;
    private final FindFilePort findFilePort;

    /** The caller's role on each file they can reach but don't own, by file id. Two queries for any number of files. */
    Map<UUID, Role> effectiveRoles(Collection<File> files, UUID callerId) {
        List<File> others = files.stream().filter(file -> !isOwner(file, callerId)).toList();
        if (callerId == null || others.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<File>> ancestors = findFilePort.findActiveAncestorDirectories(others);
        Map<UUID, FileShare> grants = grantsOn(
                Stream.concat(others.stream(), ancestors.values().stream().flatMap(List::stream)), callerId);
        Map<UUID, Role> roles = new HashMap<>();
        for (File file : others) {
            Role role = resolve(file, ancestors.get(file.getId()), grants).role();
            if (role != null) {
                roles.put(file.getId(), role);
            }
        }
        return roles;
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
        return resolve(file, ancestors, grantsOn(Stream.concat(Stream.of(file), ancestors.stream()), callerId));
    }

    private Map<UUID, FileShare> grantsOn(Stream<File> files, UUID callerId) {
        Set<FileId> fileIds = files.map(file -> new FileId(file.getId())).collect(Collectors.toSet());
        return findFileSharePort.findBySharedWithUserIdAndFileIdIn(callerId, fileIds).stream()
                .collect(Collectors.toMap(FileShare::getFileId, share -> share, (a, b) -> a));
    }

    private Access resolve(File file, List<File> ancestors, Map<UUID, FileShare> grants) {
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
