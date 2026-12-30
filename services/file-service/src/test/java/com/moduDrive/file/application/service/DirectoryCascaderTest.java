package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.ExtendStatementTimeoutPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.ReleaseBlocksPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
class DirectoryCascaderTest {

    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private ReleaseBlocksPort releaseBlocksPort;
    @Mock private ExtendStatementTimeoutPort extendStatementTimeoutPort;
    @InjectMocks private DirectoryCascader directoryCascader;

    private final NamespaceId namespaceId = new NamespaceId(UUID.randomUUID());
    private final LocalDateTime trashedAt = LocalDateTime.now();
    private final UUID deletedBy = UUID.randomUUID();

    private final File directory = trashed("/", "A", true);
    private final FileId rootId = new FileId(directory.getId());

    private File trashed(String path, String name, boolean isDirectory) {
        File file = File.withId(new FileId(UUID.randomUUID()), namespaceId, name, path,
                new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.UPLOADED, isDirectory);
        file.softDelete(trashedAt);
        return file;
    }

    // 행별 변경은 SQL이라 FilePersistenceAdapterTest에서 Postgres로 검증한다

    @Test
    @DisplayName("이동한 디렉토리의 하위 경로를 한 번에 바꾼다")
    void movesTheSubtreeInOneCall() {
        directoryCascader.movePath(namespaceId, "/A", "/C/A");

        then(saveFilePort).should().moveSubtree(namespaceId, "/A", "/C/A");
    }

    @Test
    @DisplayName("이동·휴지통·복원은 하위 연쇄 문장보다 먼저 그 트랜잭션의 쿼리 시간 제한을 늘린다")
    void extendsTheStatementTimeoutBeforeTheSubtreeStatement() {
        directoryCascader.movePath(namespaceId, "/A", "/C/A");
        directoryCascader.softDelete(directory);
        directoryCascader.restore(rootId);

        InOrder order = inOrder(extendStatementTimeoutPort, saveFilePort);
        order.verify(extendStatementTimeoutPort).extendStatementTimeout();
        order.verify(saveFilePort).moveSubtree(namespaceId, "/A", "/C/A");
        order.verify(extendStatementTimeoutPort).extendStatementTimeout();
        order.verify(saveFilePort).trashSubtree(namespaceId, "/A", trashedAt, rootId);
        order.verify(extendStatementTimeoutPort).extendStatementTimeout();
        order.verify(saveFilePort).restoreTrashedWith(rootId);
    }

    @Test
    @DisplayName("영구 삭제는 하위 행을 잠그기 전에 쿼리 시간 제한을 늘린다")
    void purgeExtendsTheStatementTimeoutFirst() {
        directoryCascader.purge(rootId, deletedBy);

        InOrder order = inOrder(extendStatementTimeoutPort, findFilePort);
        order.verify(extendStatementTimeoutPort).extendStatementTimeout();
        order.verify(findFilePort).lockTrashedWith(rootId);
    }

    @Test
    @DisplayName("전체 경로가 바뀌지 않았다면 아무 것도 하지 않는다")
    void doesNothingWhenPrefixUnchanged() {
        directoryCascader.movePath(namespaceId, "/A", "/A");

        then(findFilePort).shouldHaveNoInteractions();
        then(saveFilePort).shouldHaveNoInteractions();
        then(extendStatementTimeoutPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("휴지통으로 보낼 때 하위 전체에 디렉토리의 시각과 id를 남긴다")
    void trashesTheSubtreeUnderTheDirectorysId() {
        directoryCascader.softDelete(directory);

        then(saveFilePort).should().trashSubtree(namespaceId, "/A", trashedAt, rootId);
    }

    @Test
    @DisplayName("복원할 때 하위 전체를 한 번에 복원한다")
    void restoresTheSubtreeInOneCall() {
        directoryCascader.restore(rootId);

        then(saveFilePort).should().restoreTrashedWith(rootId);
    }

    @Test
    @DisplayName("영구 삭제할 때 하위 전체의 블록을 한 번에 풀고 한 번에 tombstone으로 만든다")
    void purgeReleasesAndTombstonesTheSubtreeOnce() {
        File deletedDirectory = trashed("/A", "하위폴더", true);
        File file = trashed("/A/하위폴더", "b.txt", false);
        given(findFilePort.lockTrashedWith(rootId))
                .willReturn(List.of(deletedDirectory, file));

        directoryCascader.purge(rootId, deletedBy);

        // purgeFiles가 버전을 지우므로 블록 참조를 먼저 해제해야 한다
        List<FileId> ids = List.of(new FileId(deletedDirectory.getId()), new FileId(file.getId()));
        InOrder order = inOrder(releaseBlocksPort, saveFilePort);
        order.verify(releaseBlocksPort).releaseBlocksOfFiles(List.of(deletedDirectory.getId(), file.getId()));
        order.verify(saveFilePort).purgeFiles(ids, deletedBy);
    }
}
