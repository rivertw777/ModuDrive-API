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
    /** 행을 먼저 잠가야 한다 */
    void markUploaded(List<File> files);
    /** 슬롯이 이미 차 있으면 비어 있으며, 같은 폴더를 만드는 두 커밋이 실패하지 않게 한다 */
    Optional<File> saveDirectoryIfAbsent(File directory);

    /** 행은 tombstone으로 남으며, 보관 기간 정리가 지우면 {@code deletedBy}가 null이다 */
    void purgeFile(FileId fileId, UUID deletedBy);

    void purgeFiles(Collection<FileId> fileIds, UUID deletedBy);

    void moveSubtree(NamespaceId namespaceId, String prefix, String newPrefix);

    void trashSubtree(NamespaceId namespaceId, String prefix, LocalDateTime trashedAt);

    void restoreSubtree(NamespaceId namespaceId, String prefix, LocalDateTime trashedAt);

    void restrictLinkedSubtree(NamespaceId namespaceId, String prefix);
}
