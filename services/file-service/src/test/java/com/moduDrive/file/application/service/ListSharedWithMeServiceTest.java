package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.in.command.ListSharedWithMeCommand;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Role;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ListSharedWithMeServiceTest {

    @Mock private FindFileSharePort findFileSharePort;
    @Mock private FindFilePort findFilePort;
    @Mock private FindMemberByIdPort findMemberByIdPort;
    @Mock private FileFavoritePort fileFavoritePort;
    @InjectMocks private ListSharedWithMeService listSharedWithMeService;

    @BeforeEach
    void noFavoritesByDefault() {
        lenient().when(fileFavoritePort.favoriteFileIdsAmong(any(), any())).thenReturn(Set.of());
    }

    private final UUID sharedWithUserId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private static final LocalDateTime SHARED_AT = LocalDateTime.of(2026, 9, 1, 9, 0);
    private final ListSharedWithMeCommand command = new ListSharedWithMeCommand(sharedWithUserId, null, 100);

    private FileShare makeShare(UUID fileId, Role role) {
        return FileShare.withId(new FileShareId(UUID.randomUUID()), new FileShareFileId(fileId),
                new FileShareOwnerId(ownerId), new FileShareSharedWithUserId(sharedWithUserId),
                new FileShareRole(role), SHARED_AT);
    }

    private File makeFile(UUID fileId, FileStatus status) {
        return File.withId(new FileId(fileId), new FileNamespaceId(UUID.randomUUID()),
                new FileName("report.pdf"), new FilePath("/1/docs"),
                new FileOwnerId(ownerId), null, null, status, new FileIsDirectory(false));
    }

    private File makeEntry(UUID fileId, String name, String path, boolean directory) {
        return File.withId(new FileId(fileId), new FileNamespaceId(UUID.randomUUID()),
                new FileName(name), new FilePath(path),
                new FileOwnerId(ownerId), null, null, FileStatus.UPLOADED, new FileIsDirectory(directory));
    }

    @Nested
    @DisplayName("공유받은 파일이 있을 때")
    class WhenSharesExist {

        @Test
        void returnsSharedFilesWithSharerAndRole() {
            UUID fileId = UUID.randomUUID();
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.EDITOR)), null));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId))))
                    .willReturn(List.of(makeFile(fileId, FileStatus.UPLOADED)));
            given(findMemberByIdPort.findMembersByIdsOrUnknown(Set.of(ownerId)))
                    .willReturn(Map.of(ownerId, new MemberSummary("홍길동", "owner@modudrive.com")));

            List<FileView> result = listSharedWithMeService.listSharedWithMe(command).content();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).file().getId()).isEqualTo(fileId);
            assertThat(result.get(0).callerRole()).isEqualTo(Role.EDITOR);
            assertThat(result.get(0).sharedByName()).isEqualTo("홍길동");
            assertThat(result.get(0).sharedByEmail()).isEqualTo("owner@modudrive.com");
            assertThat(result.get(0).sharedAt()).isEqualTo(SHARED_AT);
        }

        @Test
        @DisplayName("다음 페이지 커서와 화면에 뜰 파일의 별표를 함께 돌려준다")
        void passesTheCursorOnAndMarksStars() {
            UUID fileId = UUID.randomUUID();
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.VIEWER)), "next"));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId))))
                    .willReturn(List.of(makeFile(fileId, FileStatus.UPLOADED)));
            given(findMemberByIdPort.findMembersByIdsOrUnknown(Set.of(ownerId)))
                    .willReturn(Map.of(ownerId, FindMemberByIdPort.UNKNOWN_MEMBER));
            given(fileFavoritePort.favoriteFileIdsAmong(sharedWithUserId, Set.of(fileId))).willReturn(Set.of(fileId));

            CursorPage<FileView> result = listSharedWithMeService.listSharedWithMe(command);

            assertThat(result.nextCursor()).isEqualTo("next");
            assertThat(result.content().get(0).file().isFavorite()).isTrue();
        }

        @Test
        @DisplayName("공유한 사람 조회가 실패하면 unknown으로 표시하고 목록은 유지한다")
        void degradesSharerToUnknownWhenLookupFails() {
            UUID fileId = UUID.randomUUID();
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.VIEWER)), null));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId))))
                    .willReturn(List.of(makeFile(fileId, FileStatus.UPLOADED)));
            given(findMemberByIdPort.findMembersByIdsOrUnknown(Set.of(ownerId)))
                    .willReturn(Map.of(ownerId, FindMemberByIdPort.UNKNOWN_MEMBER));

            List<FileView> result = listSharedWithMeService.listSharedWithMe(command).content();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).sharedByName()).isNull();
            assertThat(result.get(0).sharedByEmail()).isNull();
        }

        @Test
        void excludesDeletedFiles() {
            UUID fileId = UUID.randomUUID();
            lenient().when(findMemberByIdPort.findMembersByIdsOrUnknown(any()))
                    .thenReturn(Map.of(ownerId, new MemberSummary("홍길동", "owner@modudrive.com")));
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.VIEWER)), null));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId))))
                    .willReturn(List.of(makeFile(fileId, FileStatus.TRASHED)));

            assertThat(listSharedWithMeService.listSharedWithMe(command).content()).isEmpty();
        }

        @Test
        void skipsSharesWhoseFileNoLongerExists() {
            UUID fileId = UUID.randomUUID();
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.VIEWER)), null));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId))))
                    .willReturn(List.of());

            assertThat(listSharedWithMeService.listSharedWithMe(command).content()).isEmpty();
        }

        @Test
        @DisplayName("파일이 다른 직접 공유 폴더 아래에 있어도 최상위엔 둘 다 뜬다")
        void listsBothAFileAndItsSeparatelySharedAncestorFolder() {
            UUID folderId = UUID.randomUUID();
            UUID fileId = UUID.randomUUID();
            // a is shared as EDITOR, then its parent folder b as VIEWER, to the same person.
            File folder = makeEntry(folderId, "b", "/", true);
            File nestedFile = makeEntry(fileId, "a.txt", "/b", false);
            lenient().when(findMemberByIdPort.findMembersByIdsOrUnknown(any()))
                    .thenReturn(Map.of(ownerId, new MemberSummary("홍길동", "owner@modudrive.com")));
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100))
                    .willReturn(new CursorPage<>(List.of(makeShare(fileId, Role.EDITOR), makeShare(folderId, Role.VIEWER)), null));
            given(findFilePort.findFilesByIds(List.of(new FileId(fileId), new FileId(folderId))))
                    .willReturn(List.of(nestedFile, folder));

            List<FileView> result = listSharedWithMeService.listSharedWithMe(command).content();

            assertThat(result).extracting(v -> v.file().getId()).containsExactlyInAnyOrder(fileId, folderId);
        }
    }

    @Nested
    @DisplayName("공유받은 파일이 없을 때")
    class WhenNoSharesExist {

        @Test
        void returnsEmptyList() {
            given(findFileSharePort.findSharedWithUserPage(sharedWithUserId, null, 100)).willReturn(new CursorPage<>(List.of(), null));

            assertThat(listSharedWithMeService.listSharedWithMe(command).content()).isEmpty();
        }
    }
}
