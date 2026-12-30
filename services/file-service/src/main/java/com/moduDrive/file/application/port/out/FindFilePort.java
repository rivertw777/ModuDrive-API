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

    /** 없는 id는 빠지며 순서는 ids와 다를 수 있다 */
    List<File> findFilesByIds(Collection<FileId> fileIds);

    List<File> findActiveByNamespaceIdAndPath(NamespaceId namespaceId, String path);

    DirectoryPage findDirectoryPage(NamespaceId namespaceId, String path, DirectorySort sort, String cursor, int limit);

    Optional<File> findActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name);

    List<File> findActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names);

    Set<String> findActiveNamesByNamespaceIdAndPath(NamespaceId namespaceId, String path);

    /** 커밋이 버전을 추가하는 동안 휴지통으로 가지 않도록 행을 잠근다 */
    Optional<File> lockActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name);

    List<File> lockActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names);

    Optional<File> lockById(FileId fileId);

    /** 루트에 가까운 순서로 반환한다 */
    List<File> findActiveAncestorDirectories(NamespaceId namespaceId, String path);

    /** 조상이 없는 파일도 결과에 항목이 있다 */
    Map<UUID, List<File>> findActiveAncestorDirectories(Collection<File> files);

    /** 활성 행까지 잠그면 커밋과 교착될 수 있어 TRASHED만 잠근다 */
    List<File> lockTrashedByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix);

    List<File> findByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix);

    List<File> findTrashedNotPurged(NamespaceId namespaceId);

    /** 같은 경로의 폴더를 여러 번 버렸으면 모두 반환한다 */
    List<File> findTrashedDirectoriesAt(NamespaceId namespaceId, String fullPath);

    List<File> findByNamespaceIdAndNameContaining(NamespaceId namespaceId, String query);

    List<File> findByNamespaceId(NamespaceId namespaceId);

    List<File> findExpiredTrash(LocalDateTime cutoff);
}
