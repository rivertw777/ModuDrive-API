package com.moduDrive.file.application.port.out;

import com.moduDrive.file.application.port.in.usecase.DirectoryPage;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface FindFilePort {

    Optional<File> findById(FileId fileId);

    /** Missing ids are left out; the order is not the order of the ids. */
    List<File> findFilesByIds(Collection<FileId> fileIds);

    List<File> findActiveByNamespaceIdAndPath(NamespaceId namespaceId, String path);

    DirectoryPage findDirectoryPage(NamespaceId namespaceId, String path, DirectorySort sort, String cursor, int limit);

    Optional<File> findActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name);

    List<File> findActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names);

    Set<String> findActiveNamesByNamespaceIdAndPath(NamespaceId namespaceId, String path);

    /** Locks the row so the file can't be trashed while a commit adds a version. */
    Optional<File> lockActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name);

    List<File> lockActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names);

    Optional<File> lockById(FileId fileId);

    /** Every folder above the file, root-most first, in one query. */
    List<File> findActiveAncestorDirectories(NamespaceId namespaceId, String path);

    /** The same for many files in one query, by file id. Every file has an entry. */
    Map<UUID, List<File>> findActiveAncestorDirectories(Collection<File> files);

    /** Only TRASHED rows, since locking live rows could deadlock with a commit. */
    List<File> lockTrashedByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix);

    List<File> findByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix);

    List<File> findTrashedNotPurged(NamespaceId namespaceId);

    List<File> findByNamespaceIdAndNameContaining(NamespaceId namespaceId, String query);

    List<File> findByNamespaceId(NamespaceId namespaceId);

    List<File> findExpiredTrash(LocalDateTime cutoff);
}
