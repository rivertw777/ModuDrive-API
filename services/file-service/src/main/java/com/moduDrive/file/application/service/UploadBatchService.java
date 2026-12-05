package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.UploadBatchCommand;
import com.moduDrive.file.application.port.in.command.UploadBatchCommand.ConflictResolution;
import com.moduDrive.file.application.port.in.command.UploadBatchCommand.Item;
import com.moduDrive.file.application.port.in.usecase.UploadBatchUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Resolves name conflicts for an upload selection. Creates nothing. Only top-level entries are asked about. */
@UseCase
@RequiredArgsConstructor
class UploadBatchService implements UploadBatchUseCase {

    // Early check only; the commit enforces it. Keep WEB's MAX_FILE_SIZE in sync.
    static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024 * 1024;
    /** varchar(255): a 400 here instead of a 500 from the DB. */
    static final int MAX_COLUMN_LENGTH = 255;

    private final FindNamespacePort findNamespacePort;
    private final FindFilePort findFilePort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional(readOnly = true)
    @Override
    public List<UploadedItem> uploadBatch(UploadBatchCommand command) {
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(command.getUserId()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));
        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        String target = command.getTargetPath().value();
        requireTargetDirectory(namespaceId, target);

        Map<String, Node> nodes = parse(command.getItems());

        // Picked names are off-limits to numbering.
        Set<String> requested = nodes.values().stream()
                .filter(Node::isTopLevel).map(Node::name).collect(Collectors.toSet());
        // Only active entries, since a trashed item with the same name is never a conflict.
        Map<String, File> existing = findFilePort.findActiveByNamespaceIdAndPathAndNames(namespaceId, target, requested)
                .stream().collect(Collectors.toMap(File::getName, Function.identity(), (a, b) -> a));
        Set<String> taken = new HashSet<>(existing.keySet());
        boolean takenComplete = false;
        Map<String, String> finalTopNames = new HashMap<>();
        Map<String, File> replacing = new HashMap<>();
        List<String> conflicts = new ArrayList<>();

        for (Node node : nodes.values()) {
            if (!node.isTopLevel()) {
                continue;
            }
            String name = node.name();
            File clash = existing.get(name);
            if (!taken.contains(name)) {
                finalTopNames.put(name, name);
                taken.add(name);
            } else if (clash != null && clash.isDirectory() == node.directory()) {
                ConflictResolution resolution = command.getResolutions().get(name);
                if (resolution == null) {
                    conflicts.add(name);
                } else if (resolution == ConflictResolution.REPLACE) {
                    fileAccessGuard.requireOwner(clash, command.getUserId());
                    replacing.put(name, clash);
                    finalTopNames.put(name, name);
                } else if (resolution == ConflictResolution.KEEP_BOTH) {
                    if (!takenComplete) {
                        taken.addAll(findFilePort.findActiveNamesByNamespaceIdAndPath(namespaceId, target));
                        takenComplete = true;
                    }
                    finalTopNames.put(name, takeFreeName(name, node.directory(), taken, requested));
                }

            } else {
                // A file and a folder with the same name are always kept side by side without asking.
                if (!takenComplete) {
                    taken.addAll(findFilePort.findActiveNamesByNamespaceIdAndPath(namespaceId, target));
                    takenComplete = true;
                }
                finalTopNames.put(name, takeFreeName(name, node.directory(), taken, requested));
            }
        }
        if (!conflicts.isEmpty()) {
            throw new BusinessException(FileExceptionCase.FILE_BATCH_CONFLICT, Map.of("conflicts", conflicts));
        }

        List<UploadedItem> planned = new ArrayList<>(nodes.size());
        // REPLACE merges into an existing folder: same-kind names reuse the entry, a kind clash is numbered.
        Map<String, String> folderPaths = new HashMap<>();
        Set<String> mergedFolderPaths = new HashSet<>();
        Map<String, Map<String, File>> mergedChildren = new HashMap<>();
        Map<String, Set<String>> mergedTaken = new HashMap<>();
        Map<String, Set<String>> requestedSiblings = nodes.values().stream()
                .filter(node -> !node.isTopLevel())
                .collect(Collectors.groupingBy(Node::parentRelativePath, Collectors.mapping(Node::name, Collectors.toSet())));
        for (Node node : nodes.values()) {
            String parent;
            String name;
            File reused;
            if (node.isTopLevel()) {
                parent = target;
                name = finalTopNames.get(node.name());
                if (name == null) {
                    continue;
                }
                reused = replacing.get(node.name());
            } else {
                parent = folderPaths.get(node.parentRelativePath());
                if (parent == null) {
                    continue; // under a skipped top-level entry
                }
                name = node.name();
                reused = null;
                if (mergedFolderPaths.contains(parent)) {

                    Map<String, File> children = mergedChildren.computeIfAbsent(parent, path ->
                            findFilePort.findActiveByNamespaceIdAndPathAndNames(namespaceId, path,
                                            requestedSiblings.get(node.parentRelativePath())).stream()
                                    .collect(Collectors.toMap(File::getName, Function.identity(), (a, b) -> a)));
                    File clash = children.get(name);
                    if (clash != null && clash.isDirectory() == node.directory()) {
                        fileAccessGuard.requireOwner(clash, command.getUserId());
                        reused = clash;
                    } else if (clash != null) {
                        Set<String> takenHere = mergedTaken.computeIfAbsent(parent, path ->
                                new HashSet<>(findFilePort.findActiveNamesByNamespaceIdAndPath(namespaceId, path)));
                        name = takeFreeName(name, node.directory(), takenHere,
                                requestedSiblings.get(node.parentRelativePath()));
                    }
                }
            }
            if (node.directory()) {
                folderPaths.put(node.relativePath(), child(parent, name));
            }
            if (reused != null) {
                if (reused.isDirectory()) {
                    mergedFolderPaths.add(child(parent, name));
                }
                planned.add(new UploadedItem(node.relativePath(), reused.getId(), name, parent, node.directory(), true));
                continue;
            }
            // After renaming, so a " (1)" suffix that tips a name over the limit is caught too.
            if (name.length() > MAX_COLUMN_LENGTH || parent.length() > MAX_COLUMN_LENGTH) {
                throw invalidItem();
            }
            planned.add(new UploadedItem(node.relativePath(), null, name, parent, node.directory(), false));
        }
        return planned;
    }

    /** Only into the caller's own drive. */
    private void requireTargetDirectory(NamespaceId namespaceId, String target) {
        if ("/".equals(target)) {
            return;
        }
        // Must be canonical, since "//a" or "a/" would create rows no listing shows.
        if (!target.startsWith("/") || !Arrays.stream(target.substring(1).split("/", -1)).allMatch(UploadBatchService::isValidName)) {
            throw new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND);
        }
        int slash = target.lastIndexOf('/');
        String parent = slash == 0 ? "/" : target.substring(0, slash);
        boolean exists = findFilePort
                .findActiveByNamespaceIdAndPathAndName(namespaceId, parent, target.substring(slash + 1))
                .filter(File::isDirectory)
                .isPresent();
        if (!exists) {
            throw new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND);
        }
    }

    /** Parents inserted before their children. */
    private static Map<String, Node> parse(List<Item> items) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        Set<String> listed = new HashSet<>();
        for (Item item : items) {
            String relativePath = item.relativePath();
            if (relativePath == null || !listed.add(relativePath)) {
                throw invalidItem();
            }
            String[] segments = relativePath.split("/", -1);
            for (String segment : segments) {
                requireValidName(segment);
            }
            if (!item.directory()
                    && (item.size() == null || item.size() < 0 || item.size() > MAX_FILE_SIZE_BYTES)) {
                throw invalidItem();
            }
            for (int depth = 1; depth < segments.length; depth++) {
                String[] ancestor = Arrays.copyOf(segments, depth);
                Node known = nodes.putIfAbsent(String.join("/", ancestor), new Node(String.join("/", ancestor), ancestor, true));
                if (known != null && !known.directory()) {
                    throw invalidItem(); // "a.txt" listed as a file, then used as a folder
                }
            }
            if (nodes.containsKey(relativePath)) {

                if (!item.directory()) {
                    throw invalidItem();
                }
                continue;
            }
            nodes.put(relativePath, new Node(relativePath, segments, item.directory()));
        }
        return nodes;
    }

    private static void requireValidName(String segment) {
        if (!isValidName(segment)) {
            throw invalidItem();
        }
    }

    static boolean isValidName(String segment) {
        try {
            new FileName(segment);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static BusinessException invalidItem() {
        return new BusinessException(FileExceptionCase.INVALID_BATCH_ITEM);
    }

    private static String takeFreeName(String name, boolean directory, Set<String> taken, Set<String> requested) {
        FileName original = new FileName(name);
        for (int n = 1; ; n++) {
            String candidate = original.numbered(n, directory).value();
            if (!requested.contains(candidate) && taken.add(candidate)) {
                return candidate;
            }
        }
    }

    static String child(String parent, String name) {
        return "/".equals(parent) ? "/" + name : parent + "/" + name;
    }

    private record Node(String relativePath, String[] segments, boolean directory) {

        boolean isTopLevel() {
            return segments.length == 1;
        }

        String name() {
            return segments[segments.length - 1];
        }

        String parentRelativePath() {
            return relativePath.substring(0, relativePath.lastIndexOf('/'));
        }
    }
}
