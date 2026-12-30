package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.usecase.ArchiveEntry;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class ArchiveEntryCollector {

    // FileExceptionCase.ARCHIVE_TOO_LARGE의 문구와 같아야 한다
    static final int MAX_FILES = 10_000;
    static final long MAX_BYTES = 20L * 1024 * 1024 * 1024;

    private final FindFilePort findFilePort;
    private final FindFileVersionsPort findFileVersionsPort;

    List<ArchiveEntry> collect(List<File> roots) {
        Map<String, File> laidOut = new LinkedHashMap<>();
        Set<String> rootNames = new HashSet<>();
        for (File root : withoutNested(roots)) {
            String name = uniqueName(root, rootNames);
            if (!root.isDirectory()) {
                laidOut.put(name, root);
                continue;
            }
            laidOut.put(name + "/", root);
            String rootPath = root.fullPath();
            findFilePort.findByNamespaceIdAndPathStartingWith(new NamespaceId(root.getNamespaceId()), rootPath).stream()
                    .filter(descendant -> !descendant.isRemoved())
                    .forEach(descendant -> laidOut.put(
                            name + descendant.fullPath().substring(rootPath.length()) + (descendant.isDirectory() ? "/" : ""),
                            descendant));

            requireWithinLimits(laidOut.values());
        }

        Map<UUID, FileVersion> versions = findFileVersionsPort.findAllByIds(laidOut.values().stream()
                        .map(File::getCurrentVersionId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(FileVersion::getId, Function.identity()));

        List<ArchiveEntry> entries = new ArrayList<>();
        laidOut.forEach((path, file) -> {
            if (file.isDirectory()) {
                entries.add(new ArchiveEntry(path, null));
                return;
            }
            // 목록을 조회한 뒤 영구 삭제된 파일이다
            FileVersion version = versions.get(file.getCurrentVersionId());
            if (version != null) {
                entries.add(new ArchiveEntry(path, version));
            }
        });
        return entries;
    }

    /** 선택한 폴더 안의 파일을 따로 골라도 두 번 담지 않는다 */
    private static List<File> withoutNested(List<File> roots) {
        return roots.stream()
                .filter(root -> roots.stream().noneMatch(other -> other.isDirectory()
                        && other.getNamespaceId().equals(root.getNamespaceId())
                        && (root.getPath() + "/").startsWith(other.fullPath() + "/")))
                .toList();
    }

    private static void requireWithinLimits(Collection<File> files) {
        List<File> plain = files.stream().filter(file -> !file.isDirectory()).toList();
        long bytes = plain.stream().map(File::getFileSize).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        if (plain.size() > MAX_FILES || bytes > MAX_BYTES) {
            throw new BusinessException(FileExceptionCase.ARCHIVE_TOO_LARGE);
        }
    }

    /** 폴더가 다르면 이름이 같을 수 있어 뒤의 것에 번호를 붙인다 */
    private static String uniqueName(File root, Set<String> taken) {
        String name = root.getName();
        int dot = root.isDirectory() ? -1 : name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        String candidate = name;
        for (int n = 1; !taken.add(candidate); n++) {
            candidate = base + " (" + n + ")" + ext;
        }
        return candidate;
    }
}
