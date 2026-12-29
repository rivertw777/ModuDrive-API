package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaveFilePort {

    File saveFile(File file);

    List<File> saveFiles(List<File> files);
    /** The rows must be locked. */
    void markUploaded(List<File> files);
    /** Empty if the slot is taken, so two commits making the same folder don't fail one of them. */
    Optional<File> saveDirectoryIfAbsent(File directory);

    /** Keeps the row as a tombstone. {@code deletedBy} is null for the retention sweep. */
    void purgeFile(FileId fileId, UUID deletedBy);

    void purgeFiles(Collection<FileId> fileIds, UUID deletedBy);

    /** Each subtree rewrite locks the subtree top-down, then applies the {@link File} change in one statement. */
    void moveSubtree(NamespaceId namespaceId, String prefix, String newPrefix);

    void trashSubtree(NamespaceId namespaceId, String prefix, LocalDateTime trashedAt);

    void restoreSubtree(NamespaceId namespaceId, String prefix);

    /** Turns off every link scope below the prefix. */
    void restrictLinkedSubtree(NamespaceId namespaceId, String prefix);
}
