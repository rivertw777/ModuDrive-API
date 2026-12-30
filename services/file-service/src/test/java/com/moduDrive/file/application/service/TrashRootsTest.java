package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class TrashRootsTest {

    @Mock private FindFilePort findFilePort;
    @InjectMocks private TrashRoots trashRoots;

    private final NamespaceId namespaceId = new NamespaceId(UUID.randomUUID());
    private final LocalDateTime earlier = LocalDateTime.of(2026, 10, 1, 9, 0);
    private final LocalDateTime later = earlier.plusDays(1);

    private File item(String path, String name, boolean directory, LocalDateTime trashedAt) {
        File file = File.withId(new FileId(UUID.randomUUID()), namespaceId, name, path,
                new FileOwnerId(UUID.randomUUID()), null, null,
                trashedAt == null ? FileStatus.UPLOADED : FileStatus.TRASHED, directory);
        file.markTrashedAt(trashedAt);
        return file;
    }

    @Test
    @DisplayName("폴더와 함께 버린 항목은 뺀다")
    void excludesItemsTrashedWithTheirFolder() {
        File folder = item("/", "A", true, earlier);
        File child = item("/A", "b.txt", false, earlier);

        assertThat(trashRoots.rootsAmong(List.of(folder, child))).containsExactly(folder);
    }

    @Test
    @DisplayName("폴더보다 먼저 버린 항목도 폴더가 휴지통에 있는 동안은 뺀다")
    void excludesItemsTrashedBeforeTheirFolder() {
        File child = item("/A", "b.txt", false, earlier);
        File folder = item("/", "A", true, later);

        assertThat(trashRoots.rootsAmong(List.of(child, folder))).containsExactly(folder);
    }

    @Test
    @DisplayName("같은 이름으로 다시 만든 폴더에서 버린 항목은 넣고, 예전 폴더와 함께 버린 항목은 뺀다")
    void tellsAnOldFolderFromTheOneMadeAgain() {
        File oldFolder = item("/", "A", true, earlier);
        File oldChild = item("/A", "old.txt", false, earlier);
        File newChild = item("/A", "b.txt", false, later);
        given(findFilePort.findActiveAncestorDirectories(List.of(newChild)))
                .willReturn(Map.of(newChild.getId(), List.of(item("/", "A", true, null))));

        assertThat(trashRoots.rootsAmong(List.of(oldFolder, oldChild, newChild)))
                .containsExactly(oldFolder, newChild);
    }

    @Test
    @DisplayName("한 항목만 확인해도 목록과 같은 답을 낸다")
    void answersTheSameForOneItem() {
        File folder = item("/", "A", true, earlier);
        File child = item("/A", "b.txt", false, earlier);
        given(findFilePort.findTrashedDirectoriesAt(namespaceId, "/A")).willReturn(List.of(folder));
        given(findFilePort.findTrashedDirectoriesAt(namespaceId, "/")).willReturn(List.of());

        assertThat(trashRoots.isRoot(child)).isFalse();
        assertThat(trashRoots.isRoot(folder)).isTrue();
    }

    @Test
    @DisplayName("상위 폴더가 어디에도 없으면 되살릴 수 있도록 넣는다")
    void includesAnItemWhoseFolderIsGone() {
        File child = item("/A", "b.txt", false, earlier);
        given(findFilePort.findTrashedDirectoriesAt(namespaceId, "/A")).willReturn(List.of());

        assertThat(trashRoots.isRoot(child)).isTrue();
    }
}
