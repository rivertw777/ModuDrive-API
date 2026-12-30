package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 휴지통의 최상위 항목을 고른다. 나머지는 상위 폴더와 함께 복원되거나 지워진다 */
@Component
@RequiredArgsConstructor
class TrashRoots {

    private final FindFilePort findFilePort;

    boolean isRoot(File file) {
        List<File> parents = findFilePort.findTrashedDirectoriesAt(
                new NamespaceId(file.getNamespaceId()), file.getPath());
        return !rootsAmong(List.of(file), parents).isEmpty();
    }

    /** 한 namespace의 항목만 받는다 */
    List<File> rootsAmong(List<File> trashed) {
        return rootsAmong(trashed, trashed.stream().filter(File::isDirectory).toList());
    }

    private List<File> rootsAmong(List<File> files, List<File> trashedDirectories) {
        Map<String, Set<LocalDateTime>> trashedAtByPath = new HashMap<>();
        trashedDirectories.forEach(directory -> trashedAtByPath
                .computeIfAbsent(directory.fullPath(), path -> new HashSet<>()).add(directory.getTrashedAt()));

        // 상위 폴더와 다른 때에 버린 항목은, 지금 그 자리에 있는 폴더에서 따로 버린 것일 수 있다
        Map<UUID, List<File>> activeAncestors = findFilePort.findActiveAncestorDirectories(files.stream()
                .filter(file -> trashedAtByPath.containsKey(file.getPath()))
                .filter(file -> !trashedAtByPath.get(file.getPath()).contains(file.getTrashedAt()))
                .toList());

        return files.stream()
                .filter(file -> !trashedAtByPath.containsKey(file.getPath())
                        || activeAncestors.getOrDefault(file.getId(), List.of()).stream()
                                .anyMatch(ancestor -> ancestor.fullPath().equals(file.getPath())))
                .toList();
    }
}
