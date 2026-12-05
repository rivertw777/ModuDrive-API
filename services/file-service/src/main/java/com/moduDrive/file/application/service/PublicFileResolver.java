package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Anonymous routes get in with {@code fileId} alone under a LINK scope, or else with a guest invite {@code key}.
 * Every rejection is the same FILE_NOT_FOUND, so a caller can't tell which check failed.
 */
@Component
@RequiredArgsConstructor
class PublicFileResolver {

    private final FindFilePort findFilePort;
    private final FindFileSharePort findFileSharePort;
    private final FileAccessGuard fileAccessGuard;

    File resolve(String fileId, String key) {
        File target = target(fileId);
        List<File> ancestors = fileAccessGuard.ancestorDirectories(target);
        if (fileAccessGuard.linkRoleFallback(target, ancestors) != null || matchesGuestInvite(target, key, ancestors)) {
            return target;
        }
        throw notFound();
    }

    List<File> resolveChildren(String fileId, String key) {
        File dir = target(fileId);
        if (!dir.isDirectory()) {
            throw notFound();
        }
        List<File> ancestors = fileAccessGuard.ancestorDirectories(dir);
        if (fileAccessGuard.linkRoleFallback(dir, ancestors) == null && !matchesGuestInvite(dir, key, ancestors)) {
            throw notFound();
        }
        return findFilePort
                .findByNamespaceIdAndPath(new NamespaceId(dir.getNamespaceId()), dir.fullPath())
                .stream()
                .filter(f -> !f.isRemoved())
                .toList();
    }

    private File target(String fileId) {
        return parseUuid(fileId)
                .flatMap(id -> findFilePort.findById(new FileId(id)))
                .filter(file -> !file.isRemoved())
                .orElseThrow(this::notFound);
    }

    private boolean matchesGuestInvite(File target, String key, List<File> ancestors) {
        return parseUuid(key)
                .flatMap(findFileSharePort::findByToken)
                .filter(share -> mintedForTargetOrAnAncestor(share, target, ancestors))
                .isPresent();
    }

    private boolean mintedForTargetOrAnAncestor(FileShare share, File target, List<File> ancestors) {
        if (share.getFileId().equals(target.getId())) {
            return true;
        }
        return ancestors.stream().anyMatch(ancestor -> share.getFileId().equals(ancestor.getId()));
    }

    private Optional<UUID> parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private BusinessException notFound() {
        return new BusinessException(FileExceptionCase.FILE_NOT_FOUND);
    }
}
