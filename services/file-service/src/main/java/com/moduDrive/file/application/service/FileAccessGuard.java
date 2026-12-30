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
import com.moduDrive.file.domain.vo.CallerId;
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

/** 폴더 공유는 하위에 복사하지 않고 확인할 때 상속한다 */
@Component
@RequiredArgsConstructor
class FileAccessGuard {

    private final FindFileSharePort findFileSharePort;
    private final FindFilePort findFilePort;

    /** 호출자가 소유한 파일과 접근할 수 없는 파일은 결과에 없다 */
    Map<UUID, Role> effectiveRoles(Collection<File> files, CallerId callerId) {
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

    void requireOwner(File file, CallerId callerId) {
        if (!isOwner(file, callerId)) {
            throw accessDenied(file);
        }
    }

    /** 휴지통에 있는 항목은 복원과 영구 삭제만 할 수 있다 */
    void requireActive(File file) {
        if (file.isRemoved()) {
            throw new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED);
        }
    }

    void requireActiveOwner(File file, CallerId callerId) {
        requireOwner(file, callerId);
        requireActive(file);
    }

    /** 폴더와 함께 버린 항목은 그 폴더 단위로만 복원하고 영구 삭제한다 */
    void requireTrashRoot(File file) {
        if (!file.isTrashRoot()) {
            throw new BusinessException(FileExceptionCase.TRASHED_WITH_PARENT);
        }
    }

    /** 확인하면서 찾은 권한을 돌려줘 호출자가 다시 조회하지 않게 한다 */
    Access requirePermission(File file, CallerId callerId, Permission required) {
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

    /** 링크 공유로 얻은 권한이면 {@code grant}가 null이다 */
    record Access(Role role, FileShare grant) {
        static final Access NONE = new Access(null, null);
    }

    /** 직접 공유, 가장 가까운 조상의 공유, 링크 공유 순서로 먼저 찾은 것을 쓴다 */
    Access access(File file, CallerId callerId) {
        if (callerId == null) {
            return Access.NONE;
        }
        List<File> ancestors = ancestorDirectories(file);
        return resolve(file, ancestors, grantsOn(Stream.concat(Stream.of(file), ancestors.stream()), callerId));
    }

    private Map<UUID, FileShare> grantsOn(Stream<File> files, CallerId callerId) {
        Set<FileId> fileIds = files.map(file -> new FileId(file.getId())).collect(Collectors.toSet());
        return findFileSharePort.findByGranteeIdAndFileIdIn(callerId.value(), fileIds).stream()
                .collect(Collectors.toMap(FileShare::getFileId, share -> share, (a, b) -> a));
    }

    private Access resolve(File file, List<File> ancestors, Map<UUID, FileShare> grants) {
        // 뒤에서부터 봐야 가장 가까운 조상이 먼저 나온다
        FileShare grant = grants.get(file.getId());
        for (int i = ancestors.size() - 1; grant == null && i >= 0; i--) {
            grant = grants.get(ancestors.get(i).getId());
        }
        if (grant != null) {
            return new Access(grant.getRole(), grant);
        }
        return new Access(linkRoleFallback(file, ancestors), null);
    }

    /** {@code PublicFileResolver}도 이 메서드를 써서 링크 공개 판단이 같게 유지된다 */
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

    private boolean isOwner(File file, CallerId callerId) {
        return callerId != null && callerId.value().equals(file.getOwnerId());
    }
}
