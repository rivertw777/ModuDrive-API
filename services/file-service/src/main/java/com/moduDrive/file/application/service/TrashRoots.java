package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
        Map<String, List<File>> directoriesByPath = trashedDirectories.stream()
                .collect(Collectors.groupingBy(File::fullPath));
        return files.stream()
                .filter(file -> directoriesByPath.getOrDefault(file.getPath(), List.of()).stream()
                        .noneMatch(directory -> file.belongsToDirectoryTrashedAt(directory.getTrashedAt())))
                .toList();
    }
}
