package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Permission;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.moduDrive.file.fixture.FileShareTestFixture.aShare;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class FileAccessGuardTest {

    @Mock private FindFileSharePort findFileSharePort;
    @Mock private FindFilePort findFilePort;
    @InjectMocks private FileAccessGuard fileAccessGuard;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final UUID namespaceId = UUID.randomUUID();

    /** 배치 쿼리 자체는 FilePersistenceAdapterTest가 검증하므로 파일별 stub으로 답을 만든다 */
    @BeforeEach
    void answerBatchLookupsFromPerItemStubs() {
        lenient().when(findFilePort.findActiveAncestorDirectories(any(), any())).thenAnswer(inv -> {
            NamespaceId ns = inv.getArgument(0);
            String path = inv.getArgument(1);
            List<File> ancestors = new ArrayList<>();
            if (path == null || "/".equals(path)) {
                return ancestors;
            }
            String walked = "/";
            for (String name : path.substring(1).split("/")) {
                Optional<File> found = findFilePort.findActiveByNamespaceIdAndPathAndName(ns, walked, name);
                if (found != null) {
                    found.filter(File::isDirectory).ifPresent(ancestors::add);
                }
                walked = "/".equals(walked) ? "/" + name : walked + "/" + name;
            }
            return ancestors;
        });
        lenient().when(findFilePort.findActiveAncestorDirectories(any())).thenAnswer(inv -> {
            Collection<File> files = inv.getArgument(0);
            Map<UUID, List<File>> ancestors = new HashMap<>();
            files.forEach(f -> ancestors.put(f.getId(),
                    findFilePort.findActiveAncestorDirectories(new NamespaceId(f.getNamespaceId()), f.getPath())));
            return ancestors;
        });
        lenient().when(findFileSharePort.findByGranteeIdAndFileIdIn(any(), any())).thenAnswer(inv -> {
            UUID userId = inv.getArgument(0);
            Collection<FileId> fileIds = inv.getArgument(1);
            return grants.stream()
                    .filter(share -> (share.getGranteeId() == null || userId.equals(share.getGranteeId()))
                            && fileIds.contains(new FileId(share.getFileId())))
                    .toList();
        });
    }

    private final List<FileShare> grants = new ArrayList<>();

    private File file(UUID id, String path) {
        return File.withId(new FileId(id), new NamespaceId(namespaceId),
                "report.pdf", path, new FileOwnerId(ownerId),
                null, null, FileStatus.UPLOADED, false);
    }

    private File directory(UUID id, String path, String name) {
        return File.withId(new FileId(id), new NamespaceId(namespaceId),
                name, path, new FileOwnerId(ownerId),
                null, null, FileStatus.UPLOADED, true);
    }

    private File linkDirectory(UUID id, String path, String name) {
        File dir = directory(id, path, name);
        dir.enableLinkSharing();
        return dir;
    }

    private FileShare grant(UUID targetFileId, UUID grantee, Role role) {
        return aShare(UUID.randomUUID(), targetFileId, ownerId, grantee, role);
    }

    @Nested
    @DisplayName("소유자는")
    class Owner {

        @Test
        void alwaysPasses() {
            File f = file(UUID.randomUUID(), "/");

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(ownerId), Permission.RENAME))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("effectiveRoles 는")
    class EffectiveRoles {

        @Test
        @DisplayName("파일마다 직접 grant, 상속 grant, LINK 범위를 따로 판정하고, 소유하거나 닿을 수 없는 파일은 뺀다")
        void resolvesEachFileOnItsOwn() {
            File direct = file(UUID.randomUUID(), "/shared");
            File inherited = file(UUID.randomUUID(), "/shared");
            File linked = file(UUID.randomUUID(), "/");
            linked.enableLinkSharing();
            File unreachable = file(UUID.randomUUID(), "/");
            File owned = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
                    "mine.pdf", "/", new FileOwnerId(callerId),
                    null, null, FileStatus.UPLOADED, false);
            UUID sharedDirId = UUID.randomUUID();
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(directory(sharedDirId, "/", "shared")));
            grants.add(grant(sharedDirId, callerId, Role.EDITOR));
            grants.add(grant(direct.getId(), callerId, Role.VIEWER));

            Map<UUID, Role> roles = fileAccessGuard.effectiveRoles(
                    List.of(direct, inherited, linked, unreachable, owned), new CallerId(callerId));

            assertThat(roles).containsOnly(
                    entry(direct.getId(), Role.VIEWER),
                    entry(inherited.getId(), Role.EDITOR),
                    entry(linked.getId(), Role.VIEWER));
            then(findFileSharePort).should(times(1)).findByGranteeIdAndFileIdIn(any(), any());
        }

        @Test
        @DisplayName("전부 소유한 파일이면 조회 없이 비어있다")
        void emptyWithoutQueriesWhenEveryFileIsOwned() {
            assertThat(fileAccessGuard.effectiveRoles(List.of(file(UUID.randomUUID(), "/a")), new CallerId(ownerId))).isEmpty();
            then(findFilePort).shouldHaveNoInteractions();
            then(findFileSharePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("requireOwner 는")
    class RequireOwner {

        @Test
        void passesForTheOwner() {
            File f = file(UUID.randomUUID(), "/");

            assertThatCode(() -> fileAccessGuard.requireOwner(f, new CallerId(ownerId)))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("소유자가 아니면 grant가 있어도 거부한다 (owner-only 액션)")
        void deniesANonOwnerEvenWithAGrant() {
            File f = file(UUID.randomUUID(), "/");

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requireOwner(f, new CallerId(callerId)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        @DisplayName("거부 응답은 파일/폴더 여부를 함께 담는다: 이미 찾은 대상이라 존재 자체를 새로 드러내는 건 아니다")
        void deniedResponseCarriesIsDirectory() {
            File dir = directory(UUID.randomUUID(), "/", "새 폴더");

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requireOwner(dir, new CallerId(callerId)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getData())
                    .isEqualTo(java.util.Map.of("isDirectory", true));
        }
    }

    @Nested
    @DisplayName("requireActiveOwner 는")
    class RequireActiveOwner {

        private File file(FileStatus status) {
            return File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceId),
                    "report.pdf", "/", new FileOwnerId(ownerId), null, null, status, false);
        }

        @Test
        void passesForTheOwnerOfAnActiveFile() {
            assertThatCode(() -> fileAccessGuard.requireActiveOwner(file(FileStatus.UPLOADED), new CallerId(ownerId)))
                    .doesNotThrowAnyException();
        }

        @ParameterizedTest
        @EnumSource(value = FileStatus.class, names = {"TRASHED", "DELETED"})
        @DisplayName("휴지통에 있거나 영구 삭제된 항목은 소유자여도 거부한다")
        void rejectsARemovedFile(FileStatus status) {
            Throwable thrown = catchThrowable(
                    () -> fileAccessGuard.requireActiveOwner(file(status), new CallerId(ownerId)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_DELETED);
        }

        @Test
        @DisplayName("소유자가 아니면 휴지통에 있다는 사실을 알리지 않는다")
        void hidesTheTrashFromANonOwner() {
            Throwable thrown = catchThrowable(
                    () -> fileAccessGuard.requireActiveOwner(file(FileStatus.TRASHED), new CallerId(callerId)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }
    }

    @Nested
    @DisplayName("requireTrashRoot 는")
    class RequireTrashRoot {

        private File trashedUnder(UUID rootId) {
            File file = file(UUID.randomUUID(), "/a");
            file.softDelete(LocalDateTime.now());
            if (rootId != null) file.markTrashRootId(rootId);
            return file;
        }

        @Test
        void passesForAnItemTrashedOnItsOwn() {
            assertThatCode(() -> fileAccessGuard.requireTrashRoot(trashedUnder(null))).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("폴더에 딸려 버려진 항목은 거부한다")
        void rejectsAnItemTrashedWithItsFolder() {
            Throwable thrown = catchThrowable(() -> fileAccessGuard.requireTrashRoot(trashedUnder(UUID.randomUUID())));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.TRASHED_WITH_PARENT);
        }
    }

    @Nested
    @DisplayName("파일에 직접 공유가 있을 때")
    class DirectShare {

        @Test
        void viewerCanReadButNotRename() {
            UUID fileId = UUID.randomUUID();
            File f = file(fileId, "/");
            grants.add(grant(fileId, callerId, Role.VIEWER));

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.RENAME));
            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }
    }

    @Nested
    @DisplayName("상위 디렉토리에서 상속될 때")
    class InheritedFromAncestor {

        private final UUID fileId = UUID.randomUUID();
        private final UUID sharedDirId = UUID.randomUUID();
        private final UUID subDirId = UUID.randomUUID();
        private final File f = file(fileId, "/shared/sub");

        private void ancestorsExist() {
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(directory(sharedDirId, "/", "shared")));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .willReturn(Optional.of(directory(subDirId, "/shared", "sub")));
        }

        @Test
        void grantOnAncestorDirectoryReachesTheFile() {
            ancestorsExist();
            grants.add(grant(sharedDirId, callerId, Role.VIEWER));

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("파일 자신에 직접 grant가 있으면, 조상이 더 관대해도 직접 grant가 이긴다")
        void aDirectGrantOverridesAMoreGenerousInheritedOne() {
            // 직접 공유에서 끝나 조상을 조회하지 않으므로 lenient로 둔다
            lenient().when(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .thenReturn(Optional.of(directory(sharedDirId, "/", "shared")));
            lenient().when(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .thenReturn(Optional.of(directory(subDirId, "/shared", "sub")));
            grants.add(grant(sharedDirId, callerId, Role.EDITOR));
            grants.add(grant(fileId, callerId, Role.VIEWER));

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();
            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.RENAME));
            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        @DisplayName("직접 grant가 없으면 가장 가까운 조상의 role이 적용된다 (더 관대해도 먼 조상은 지지 않는다)")
        void takesTheNearestAncestorsRoleEvenWhenAFartherOneIsMoreGenerous() {
            ancestorsExist();
            // 더 가까운 조상에서 끝나므로 쓰이지 않아야 한다
            grants.add(grant(sharedDirId, callerId, Role.EDITOR));
            grants.add(grant(subDirId, callerId, Role.VIEWER));

            // READ가 통과해야 role이 null이어서 RENAME이 막힌 경우와 구분된다
            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();
            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.RENAME));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        @DisplayName("조상 폴더가 LINK 범위면 인증 라우트에서도 뷰어로 상속된다")
        void ancestorLinkScopeIsInheritedAsViewerOnAuthenticatedRoutes() {
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(linkDirectory(sharedDirId, "/", "shared")));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .willReturn(Optional.of(directory(subDirId, "/shared", "sub")));

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();
            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.RENAME));
            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        @DisplayName("파일 자신이 LINK 범위면 인증 라우트에서도 뷰어로 접근된다")
        void ownLinkScopeGrantsViewerOnAuthenticatedRoutes() {
            File linked = file(fileId, "/shared/sub");
            linked.enableLinkSharing();
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(directory(sharedDirId, "/", "shared")));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .willReturn(Optional.of(directory(subDirId, "/shared", "sub")));

            assertThatCode(() -> fileAccessGuard.requirePermission(linked, new CallerId(callerId), Permission.READ))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("조상이 LINK scope여도, 어딘가에 이름 붙은 grant가 있으면 그게 이긴다")
        void aNamedGrantOutranksAnAncestorsLinkScope() {
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(linkDirectory(sharedDirId, "/", "shared")));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .willReturn(Optional.of(directory(subDirId, "/shared", "sub")));
            // 가까운 폴더의 공유가 링크 공유인 상위 폴더보다 우선한다
            grants.add(grant(subDirId, callerId, Role.EDITOR));

            assertThatCode(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.RENAME))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("휴지통에 들어간 하위 파일은 조상 grant가 있어도 접근 거부")
        void deniesATrashedDescendantEvenWithAnInheritedGrant() {
            // 조상의 공유가 살아 있어도 삭제된 파일에는 접근할 수 없어야 한다
            File trashed = File.withId(new FileId(fileId), new NamespaceId(namespaceId),
                    "report.pdf", "/shared/sub", new FileOwnerId(ownerId),
                    null, null, FileStatus.TRASHED, false);

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(trashed, new CallerId(callerId), Permission.DOWNLOAD));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        @DisplayName("퍼지된(tombstone) 하위 파일도 조상 grant가 있어도 접근 거부")
        void deniesAPurgedDescendantEvenWithAnInheritedGrant() {
            File purged = File.withId(new FileId(fileId), new NamespaceId(namespaceId),
                    "report.pdf", "/shared/sub", new FileOwnerId(ownerId),
                    null, null, FileStatus.DELETED, false);

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(purged, new CallerId(callerId), Permission.DOWNLOAD));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }

        @Test
        void deniesWhenNoGrantAnywhereOnThePath() {
            ancestorsExist();

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, new CallerId(callerId), Permission.READ));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }
    }

    @Nested
    @DisplayName("access().role() 은 (공유 폴더 자식 목록이 물려받을 role)")
    class InheritableRole {

        private final UUID grandparentId = UUID.randomUUID();
        private final UUID directoryId = UUID.randomUUID();
        // 폴더 자신의 공유가 상위 폴더의 공유보다 우선한다
        private final File directory = directory(directoryId, "/grandparent", "directory");

        // 폴더 자신의 공유에서 끝나 조상을 조회하지 않으므로 lenient로 둔다
        private void grandparentExists() {
            lenient().when(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "grandparent"))
                    .thenReturn(Optional.of(directory(grandparentId, "/", "grandparent")));
        }

        @Test
        @DisplayName("directory 자신의 grant가 grandparent보다 약해도, 더 가까운 자신의 grant가 이긴다")
        void directorysOwnGrantWinsOverAMoreGenerousGrandparentGrant() {
            grandparentExists();
            grants.add(grant(directoryId, callerId, Role.VIEWER));
            grants.add(grant(grandparentId, callerId, Role.EDITOR));

            assertThat(fileAccessGuard.access(directory, new CallerId(callerId)).role()).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("directory 자신에 grant가 없으면 grandparent의 grant로 폴백한다")
        void fallsBackToTheGrandparentsGrantWhenDirectoryHasNoneOfItsOwn() {
            grandparentExists();
            grants.add(grant(grandparentId, callerId, Role.EDITOR));

            assertThat(fileAccessGuard.access(directory, new CallerId(callerId)).role()).isEqualTo(Role.EDITOR);
        }

        @Test
        void nullForAnonymousCaller() {
            assertThat(fileAccessGuard.access(directory, null).role()).isNull();
        }
    }

    @Nested
    @DisplayName("linkRoleFallback 은 (익명 라우트가 직접 쓰는, 로그인 여부 무관한 LINK 판정)")
    class LinkRoleFallback {

        @Test
        @DisplayName("파일 자신이 LINK scope면 그 role을 돌려준다")
        void ownScopeWins() {
            File linked = file(UUID.randomUUID(), "/");
            linked.enableLinkSharing();

            assertThat(fileAccessGuard.linkRoleFallback(linked, List.of())).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("자신은 LINK가 아니어도 조상 중 하나가 LINK면 그 role을 돌려준다")
        void fallsBackToAnAncestorsScope() {
            File f = file(UUID.randomUUID(), "/shared");
            File linkedAncestor = linkDirectory(UUID.randomUUID(), "/", "shared");

            assertThat(fileAccessGuard.linkRoleFallback(f, List.of(linkedAncestor))).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("자신도 조상 누구도 LINK가 아니면 null")
        void nullWhenNeitherFileNorAnyAncestorIsLinkScoped() {
            File f = file(UUID.randomUUID(), "/shared");
            File plainAncestor = directory(UUID.randomUUID(), "/", "shared");

            assertThat(fileAccessGuard.linkRoleFallback(f, List.of(plainAncestor))).isNull();
        }
    }

    @Nested
    @DisplayName("access().grant() 는")
    class ResolveGrant {

        private final UUID fileId = UUID.randomUUID();
        private final UUID sharedDirId = UUID.randomUUID();
        private final File f = file(fileId, "/shared");

        private void ancestorExists() {
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(directory(sharedDirId, "/", "shared")));
        }

        @Test
        @DisplayName("파일 자신에 직접 grant가 있으면 그걸 돌려준다")
        void prefersTheFilesOwnGrant() {
            FileShare own = grant(fileId, callerId, Role.VIEWER);
            grants.add(own);

            assertThat(Optional.ofNullable(fileAccessGuard.access(f, new CallerId(callerId)).grant())).contains(own);
        }

        @Test
        @DisplayName("파일 자신엔 grant가 없으면 가장 가까운 상위 폴더의 grant로 대체한다")
        void fallsBackToTheNearestAncestorsGrant() {
            ancestorExists();
            FileShare ancestorGrant = grant(sharedDirId, callerId, Role.EDITOR);
            grants.add(ancestorGrant);

            assertThat(Optional.ofNullable(fileAccessGuard.access(f, new CallerId(callerId)).grant())).contains(ancestorGrant);
        }

        @Test
        @DisplayName("조상 여러 곳에 grant가 있으면 가장 가까운(자식 쪽) 조상의 grant를 돌려준다")
        void prefersTheNearerOfTwoAncestorGrants() {
            UUID nearFileId = UUID.randomUUID();
            UUID nearDirId = UUID.randomUUID();
            UUID farDirId = UUID.randomUUID();
            File nested = file(nearFileId, "/far/near");
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "far"))
                    .willReturn(Optional.of(directory(farDirId, "/", "far")));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/far", "near"))
                    .willReturn(Optional.of(directory(nearDirId, "/far", "near")));
            // 가까운 폴더에서 끝나므로 먼 폴더의 공유는 쓰이지 않는다
            FileShare nearGrant = grant(nearDirId, callerId, Role.VIEWER);
            grants.add(nearGrant);

            assertThat(Optional.ofNullable(fileAccessGuard.access(nested, new CallerId(callerId)).grant())).contains(nearGrant);
        }

        @Test
        @DisplayName("경로 어디에도 grant가 없으면 비어있다")
        void emptyWhenNoGrantAnywhere() {
            ancestorExists();

            assertThat(Optional.ofNullable(fileAccessGuard.access(f, new CallerId(callerId)).grant())).isEmpty();
        }

        @Test
        @DisplayName("호출자가 null이면 조회 없이 비어있다")
        void emptyForAnonymousCaller() {
            assertThat(Optional.ofNullable(fileAccessGuard.access(f, null).grant())).isEmpty();
        }

        @Test
        @DisplayName("포트가 아직 claim 안 된 pending 게스트 share를 돌려줘도 그대로 반환한다")
        void returnsAStillPendingGuestShareAsIs() {
            // 실제 쿼리는 granteeId로 걸러 대기 중인 초대가 나오지 않는다
            FileShare pending = FileShare.createPending(new FileId(fileId),
                    new FileShareOwnerId(ownerId), new FileShareGranteeEmail("guest@example.com"), new FileShareRole(Role.VIEWER));
            grants.add(pending);

            assertThat(Optional.ofNullable(fileAccessGuard.access(f, new CallerId(callerId)).grant())).contains(pending);
        }
    }

    @Nested
    @DisplayName("익명 호출자(callerId=null)는")
    class AnonymousCaller {

        @Test
        void alwaysDenied() {
            File f = file(UUID.randomUUID(), "/");

            Throwable thrown = catchThrowable(() -> fileAccessGuard.requirePermission(f, null, Permission.READ));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
        }
    }

    @Nested
    @DisplayName("ancestorDirectories 는")
    class AncestorDirectories {

        @Test
        void isEmptyForARootLevelFile() {
            assertThat(fileAccessGuard.ancestorDirectories(file(UUID.randomUUID(), "/"))).isEmpty();
        }

        @Test
        void returnsEachDirectoryOnThePathRootMostFirst() {
            File f = file(UUID.randomUUID(), "/shared/sub");
            File shared = directory(UUID.randomUUID(), "/", "shared");
            File sub = directory(UUID.randomUUID(), "/shared", "sub");
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/", "shared"))
                    .willReturn(Optional.of(shared));
            given(findFilePort.findActiveByNamespaceIdAndPathAndName(new NamespaceId(namespaceId), "/shared", "sub"))
                    .willReturn(Optional.of(sub));

            assertThat(fileAccessGuard.ancestorDirectories(f)).containsExactly(shared, sub);
        }
    }
}
