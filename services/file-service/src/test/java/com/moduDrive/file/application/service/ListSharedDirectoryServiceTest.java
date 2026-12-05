package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListSharedDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort.MemberSummary;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.exception.FileExceptionCase;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ListSharedDirectoryServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private FindFileSharePort findFileSharePort;
    @Mock private FileFavoritePort fileFavoritePort;
    @Mock private FindMemberByIdPort findMemberByIdPort;
    @Mock private FileAccessGuard fileAccessGuard;
    @InjectMocks private ListSharedDirectoryService listSharedDirectoryService;

    @BeforeEach
    void defaults() {
        lenient().when(fileFavoritePort.favoriteFileIds(any())).thenReturn(Set.of());
        lenient().when(fileAccessGuard.requirePermission(any(), any(), any())).thenReturn(FileAccessGuard.Access.NONE);
        lenient().when(findMemberByIdPort.findMemberByIdOrUnknown(any())).thenReturn(new MemberSummary("홍길동", "owner@modudrive.com"));
        lenient().when(findFileSharePort.findBySharedWithUserIdAndFileIdIn(any(), any())).thenReturn(List.of());
    }

    private final UUID dirId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final UUID namespaceId = UUID.randomUUID();
    private final ListSharedDirectoryCommand command = new ListSharedDirectoryCommand(dirId, callerId);

    private File entry(String name, String path, boolean directory, FileStatus status) {
        return File.withId(new FileId(UUID.randomUUID()), new FileNamespaceId(namespaceId),
                new FileName(name), new FilePath(path), new FileOwnerId(UUID.randomUUID()),
                null, null, status, new FileIsDirectory(directory));
    }

    /** A child the caller owns, since every file in a namespace shares one owner. It is the owner browsing
     * their own folder through the shared-directory route, as {@link WhenAccessible#markFavoriteAppliesToAnOwnedChildToo} needs. */
    private File ownEntry(String name, String path, boolean directory, FileStatus status) {
        return File.withId(new FileId(UUID.randomUUID()), new FileNamespaceId(namespaceId),
                new FileName(name), new FilePath(path), new FileOwnerId(callerId),
                null, null, status, new FileIsDirectory(directory));
    }

    private File dir() {
        return File.withId(new FileId(dirId), new FileNamespaceId(namespaceId),
                new FileName("shared"), new FilePath("/"), new FileOwnerId(UUID.randomUUID()),
                null, null, FileStatus.UPLOADED, new FileIsDirectory(true));
    }

    @Nested
    @DisplayName("접근 가능한 디렉토리를 조회할 때")
    class WhenAccessible {

        @Test
        void returnsNonDeletedChildren() {
            File child = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            File trashed = entry("b.txt", "/shared", false, FileStatus.TRASHED);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(child, trashed));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).extracting(FileView::file).containsExactly(child);
        }

        @Test
        @DisplayName("소유자가 이 라우트로 자기 폴더를 볼 때도 즐겨찾기 별이 표시된다")
        void markFavoriteAppliesToAnOwnedChildToo() {
            File ownChild = ownEntry("mine.txt", "/shared", false, FileStatus.UPLOADED);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(ownChild));
            given(fileFavoritePort.favoriteFileIds(callerId)).willReturn(Set.of(ownChild.getId()));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).file().isFavorite()).isTrue();
        }

        @Test
        @DisplayName("자식 파일도 폴더 자체의 공유 정보(공유한 사용자/공유된 날짜)를 그대로 물려받는다")
        void childrenInheritTheDirectorysShareAttribution() {
            File child = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            LocalDateTime sharedAt = LocalDateTime.of(2026, 9, 4, 14, 10);
            FileShare grant = FileShare.withId(new FileShare.FileShareId(UUID.randomUUID()),
                    new FileShare.FileShareFileId(dirId), new FileShare.FileShareOwnerId(UUID.randomUUID()),
                    new FileShare.FileShareSharedWithUserId(callerId), new FileShare.FileShareRole(Role.VIEWER),
                    sharedAt);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(child));
            given(fileAccessGuard.requirePermission(any(File.class), eq(callerId), eq(Permission.READ)))
                    .willReturn(new FileAccessGuard.Access(Role.VIEWER, grant));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).sharedByName()).isEqualTo("홍길동");
            assertThat(result.get(0).sharedAt()).isEqualTo(sharedAt);
            assertThat(result.get(0).callerRole()).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("자식이 호출자에게 따로 직접 공유돼 있어도 목록에 그대로 뜨고, 직접 공유의 권한/날짜가 우선한다")
        void includesAChildWithItsOwnDirectShareUsingTheDirectGrantsRoleAndDate() {
            File plainChild = entry("b.txt", "/shared", false, FileStatus.UPLOADED);
            File individuallySharedChild = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            LocalDateTime directSharedAt = LocalDateTime.of(2026, 9, 8, 9, 0);
            FileShare directGrant = FileShare.withId(new FileShare.FileShareId(UUID.randomUUID()),
                    new FileShare.FileShareFileId(individuallySharedChild.getId()),
                    new FileShare.FileShareOwnerId(UUID.randomUUID()),
                    new FileShare.FileShareSharedWithUserId(callerId), new FileShare.FileShareRole(Role.EDITOR),
                    directSharedAt);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(plainChild, individuallySharedChild));
            given(fileAccessGuard.requirePermission(any(File.class), eq(callerId), eq(Permission.READ)))
                    .willReturn(new FileAccessGuard.Access(Role.VIEWER, null));
            given(findFileSharePort.findBySharedWithUserIdAndFileIdIn(eq(callerId), any()))
                    .willReturn(List.of(directGrant));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).extracting(FileView::file).containsExactlyInAnyOrder(plainChild, individuallySharedChild);
            FileView directView = result.stream()
                    .filter(v -> v.file().equals(individuallySharedChild))
                    .findFirst().orElseThrow();
            assertThat(directView.callerRole()).isEqualTo(Role.EDITOR);
            assertThat(directView.sharedAt()).isEqualTo(directSharedAt);
            FileView plainView = result.stream().filter(v -> v.file().equals(plainChild)).findFirst().orElseThrow();
            assertThat(plainView.callerRole()).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("직접 공유 권한이 상속 권한보다 약해도, 직접 공유가 그대로 이긴다 (FileAccessGuard.access와 동일 규칙)")
        void aDirectGrantWinsOutrightEvenWhenWeakerThanTheInheritedRole() {
            File individuallySharedChild = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            LocalDateTime directSharedAt = LocalDateTime.of(2026, 9, 8, 9, 0);
            FileShare directGrant = FileShare.withId(new FileShare.FileShareId(UUID.randomUUID()),
                    new FileShare.FileShareFileId(individuallySharedChild.getId()),
                    new FileShare.FileShareOwnerId(UUID.randomUUID()),
                    new FileShare.FileShareSharedWithUserId(callerId), new FileShare.FileShareRole(Role.VIEWER),
                    directSharedAt);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(individuallySharedChild));
            given(fileAccessGuard.requirePermission(any(File.class), eq(callerId), eq(Permission.READ)))
                    .willReturn(new FileAccessGuard.Access(Role.EDITOR, null));
            given(findFileSharePort.findBySharedWithUserIdAndFileIdIn(eq(callerId), any()))
                    .willReturn(List.of(directGrant));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).callerRole()).isEqualTo(Role.VIEWER);
            assertThat(result.get(0).sharedAt()).isEqualTo(directSharedAt);
        }
    }

    @Nested
    @DisplayName("링크로만 들어온 방문자가 조회할 때")
    class WhenLinkOnly {

        @Test
        @DisplayName("공유한 사용자와 공유된 날짜를 비우고 member도 조회하지 않는다")
        void hidesTheOwner() {
            File child = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(child));
            given(fileAccessGuard.requirePermission(any(File.class), eq(callerId), eq(Permission.READ)))
                    .willReturn(new FileAccessGuard.Access(Role.VIEWER, null));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).callerRole()).isEqualTo(Role.VIEWER);
            assertThat(result.get(0).sharedByName()).isNull();
            assertThat(result.get(0).sharedByEmail()).isNull();
            assertThat(result.get(0).sharedAt()).isNull();
            then(findMemberByIdPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("따로 직접 공유받은 자식만 공유한 사용자가 보인다")
        void showsTheOwnerOnlyOnADirectlySharedChild() {
            File plainChild = entry("b.txt", "/shared", false, FileStatus.UPLOADED);
            File directChild = entry("a.txt", "/shared", false, FileStatus.UPLOADED);
            FileShare directGrant = FileShare.withId(new FileShare.FileShareId(UUID.randomUUID()),
                    new FileShare.FileShareFileId(directChild.getId()), new FileShare.FileShareOwnerId(UUID.randomUUID()),
                    new FileShare.FileShareSharedWithUserId(callerId), new FileShare.FileShareRole(Role.VIEWER),
                    LocalDateTime.of(2026, 9, 8, 9, 0));
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            given(findFilePort.findByNamespaceIdAndPath(new NamespaceId(namespaceId), "/shared"))
                    .willReturn(List.of(plainChild, directChild));
            given(fileAccessGuard.requirePermission(any(File.class), eq(callerId), eq(Permission.READ)))
                    .willReturn(new FileAccessGuard.Access(Role.VIEWER, null));
            given(findFileSharePort.findBySharedWithUserIdAndFileIdIn(eq(callerId), any()))
                    .willReturn(List.of(directGrant));

            List<FileView> result = listSharedDirectoryService.listSharedDirectory(command);

            assertThat(result).filteredOn(v -> v.file().equals(plainChild))
                    .singleElement().extracting(FileView::sharedByName).isNull();
            assertThat(result).filteredOn(v -> v.file().equals(directChild))
                    .singleElement().extracting(FileView::sharedByName).isEqualTo("홍길동");
        }
    }

    @Nested
    @DisplayName("대상이 디렉토리가 아닐 때")
    class WhenNotADirectory {

        @Test
        void throwsDirectoryNotFound() {
            given(findFilePort.findById(command.getDirectoryId()))
                    .willReturn(Optional.of(entry("report.pdf", "/", false, FileStatus.UPLOADED)));

            Throwable thrown = catchThrowable(() -> listSharedDirectoryService.listSharedDirectory(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.DIRECTORY_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("호출자에게 접근 권한이 없을 때")
    class WhenAccessDenied {

        @Test
        void propagatesAccessDenied() {
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.of(dir()));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requirePermission(any(File.class), eq(callerId), eq(Permission.READ));

            Throwable thrown = catchThrowable(() -> listSharedDirectoryService.listSharedDirectory(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }
    }

    @Nested
    @DisplayName("디렉토리가 없을 때")
    class WhenNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.findById(command.getDirectoryId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> listSharedDirectoryService.listSharedDirectory(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
        }
    }
}
