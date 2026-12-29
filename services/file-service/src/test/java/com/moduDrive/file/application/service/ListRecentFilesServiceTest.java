package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.in.command.ListRecentFilesCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFileAccessPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileAccess;
import com.moduDrive.file.domain.model.FileAccess.FileAccessFileId;
import com.moduDrive.file.domain.model.FileAccess.FileAccessUserId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.Namespace.NamespaceQuotaBytes;
import com.moduDrive.file.domain.model.Namespace.NamespaceRootPath;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ListRecentFilesServiceTest {

    @Mock private FindFileAccessPort findFileAccessPort;
    @Mock private FindFilePort findFilePort;
    @Mock private FindNamespacePort findNamespacePort;
    @Mock private FileFavoritePort fileFavoritePort;
    @Mock private FileAccessGuard fileAccessGuard;
    @InjectMocks private ListRecentFilesService listRecentFilesService;

    @BeforeEach
    void defaults() {
        lenient().when(fileFavoritePort.favoriteFileIdsAmong(any(), any())).thenReturn(Set.of());
        lenient().when(fileAccessGuard.effectiveRoles(any(), any())).thenReturn(Map.of());
    }

    private final UUID userId = UUID.randomUUID();
    private final UUID ownNamespaceId = UUID.randomUUID();
    private final ListRecentFilesCommand command = new ListRecentFilesCommand(userId, 20);

    private File makeFile(UUID fileId, UUID namespaceId, FileStatus status) {
        return makeEntry(fileId, namespaceId, status, false);
    }

    private File makeEntry(UUID fileId, UUID namespaceId, FileStatus status, boolean directory) {
        return File.withId(
                new FileId(fileId), new FileNamespaceId(namespaceId),
                new FileName("report.pdf"), new FilePath("/1/docs"),
                new FileOwnerId(UUID.randomUUID()), null, null, status, new FileIsDirectory(directory));
    }

    private FileAccess makeAccess(UUID fileId) {
        return FileAccess.of(new FileAccessUserId(userId), new FileAccessFileId(fileId), LocalDateTime.now());
    }

    private void givenOwnNamespace() {
        given(findNamespacePort.findByUserId(new NamespaceUserId(userId))).willReturn(Optional.of(
                Namespace.withId(new Namespace.NamespaceId(ownNamespaceId), new NamespaceUserId(userId),
                        new NamespaceRootPath("/" + userId), new NamespaceQuotaBytes(1_000_000L))));
    }

    @Nested
    @DisplayName("최근 접근한 파일이 있을 때")
    class WhenRecentAccessExists {

        @Test
        void returnsFilesInAccessOrderExcludingDeleted() {
            UUID activeFileId = UUID.randomUUID();
            UUID deletedFileId = UUID.randomUUID();
            LocalDateTime accessedAt = LocalDateTime.of(2026, 9, 4, 13, 25);
            givenOwnNamespace();

            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20))
                    .willReturn(List.of(
                            FileAccess.of(new FileAccessUserId(userId), new FileAccessFileId(activeFileId), accessedAt),
                            makeAccess(deletedFileId)));
            given(findFilePort.findFilesByIds(List.of(new FileId(activeFileId), new FileId(deletedFileId))))
                    .willReturn(List.of(makeFile(activeFileId, ownNamespaceId, FileStatus.UPLOADED), makeFile(deletedFileId, ownNamespaceId, FileStatus.TRASHED)));

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).extracting(v -> v.file().getId()).containsExactly(activeFileId);
            // The recent-files response surfaces "when opened", not the file's updatedAt.
            assertThat(result.get(0).accessedAt()).isEqualTo(accessedAt);
        }

        @Test
        @DisplayName("디렉토리는 최근 목록에서 제외한다")
        void excludesDirectories() {
            UUID fileId = UUID.randomUUID();
            UUID dirId = UUID.randomUUID();
            givenOwnNamespace();

            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20))
                    .willReturn(List.of(makeAccess(dirId), makeAccess(fileId)));
            given(findFilePort.findFilesByIds(List.of(new FileId(dirId), new FileId(fileId))))
                    .willReturn(List.of(makeEntry(dirId, ownNamespaceId, FileStatus.UPLOADED, true), makeEntry(fileId, ownNamespaceId, FileStatus.UPLOADED, false)));

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).extracting(v -> v.file().getId()).containsExactly(fileId);
        }
    }

    @Nested
    @DisplayName("최근 접근한 파일이 없을 때")
    class WhenNoRecentAccess {

        @Test
        void returnsEmptyList() {
            givenOwnNamespace();
            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20)).willReturn(List.of());

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("더 이상 접근 권한이 없는 파일일 때")
    class WhenNoLongerAccessible {

        @Test
        void excludesFileNotOwnedAndNotShared() {
            UUID otherUsersFileId = UUID.randomUUID();
            UUID otherNamespaceId = UUID.randomUUID();
            givenOwnNamespace();

            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20))
                    .willReturn(List.of(makeAccess(otherUsersFileId)));
            given(findFilePort.findFilesByIds(List.of(new FileId(otherUsersFileId))))
                    .willReturn(List.of(makeFile(otherUsersFileId, otherNamespaceId, FileStatus.UPLOADED)));
            // defaults() already stubs effectiveRoles to empty: no access, direct or inherited.

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).isEmpty();
        }

        @Test
        void includesFileStillSharedWithUser() {
            UUID sharedFileId = UUID.randomUUID();
            UUID otherNamespaceId = UUID.randomUUID();
            File shared = makeFile(sharedFileId, otherNamespaceId, FileStatus.UPLOADED);
            givenOwnNamespace();

            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20))
                    .willReturn(List.of(makeAccess(sharedFileId)));
            given(findFilePort.findFilesByIds(List.of(new FileId(sharedFileId))))
                    .willReturn(List.of(shared));
            given(fileAccessGuard.effectiveRoles(List.of(shared), userId)).willReturn(Map.of(shared.getId(), Role.VIEWER));

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).extracting(v -> v.file().getId()).containsExactly(sharedFileId);
        }

        @Test
        @DisplayName("직접 공유는 없어도 상위 폴더를 통해 상속 접근 중이면 포함한다")
        void includesFileOnlyReachableThroughAnInheritedFolderGrant() {
            UUID inheritedFileId = UUID.randomUUID();
            UUID otherNamespaceId = UUID.randomUUID();
            File inherited = makeFile(inheritedFileId, otherNamespaceId, FileStatus.UPLOADED);
            givenOwnNamespace();

            given(findFileAccessPort.findByUserIdOrderByAccessedAtDesc(userId, 20))
                    .willReturn(List.of(makeAccess(inheritedFileId)));
            given(findFilePort.findFilesByIds(List.of(new FileId(inheritedFileId))))
                    .willReturn(List.of(inherited));
            // No direct share on this file at all: access comes only from an ancestor folder's
            // grant, exactly like opening it via GetFileService does.
            given(fileAccessGuard.effectiveRoles(List.of(inherited), userId)).willReturn(Map.of(inherited.getId(), Role.EDITOR));

            List<FileView> result = listRecentFilesService.listRecentFiles(command);

            assertThat(result).extracting(v -> v.file().getId()).containsExactly(inheritedFileId);
        }
    }
}
