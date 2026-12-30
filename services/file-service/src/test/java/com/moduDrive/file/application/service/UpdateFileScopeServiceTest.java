package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.UpdateFileScopeCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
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
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class UpdateFileScopeServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private FileAccessGuard fileAccessGuard;
    @Mock private TransactionTemplate transactionTemplate;
    @InjectMocks private UpdateFileScopeService updateFileScopeService;

    private final UUID fileId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void runTransactionsInline() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(inv ->
                inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    private File makeFile() {
        return File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
                "report.pdf", "/1", new FileOwnerId(ownerId),
                null, null, FileStatus.UPLOADED, false);
    }

    private void givenFile(File file) {
        lenient().when(findFilePort.findById(new FileId(fileId))).thenReturn(Optional.of(file));
        lenient().when(findFilePort.lockById(new FileId(fileId))).thenReturn(Optional.of(file));
    }

    private UpdateFileScopeCommand command(ShareScope scope) {
        return command(scope, Role.VIEWER);
    }

    private UpdateFileScopeCommand command(ShareScope scope, Role role) {
        return new UpdateFileScopeCommand(new FileId(fileId), new CallerId(ownerId), scope, role);
    }

    @Nested
    @DisplayName("RESTRICTED 파일을 LINK로 전환할 때")
    class WhenSwitchingToLink {

        @Test
        void switchesScopeToLinkWithAViewerRole() {
            givenFile(makeFile());
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            File result = updateFileScopeService.updateFileScope(command(ShareScope.LINK));

            assertThat(result.getAccessScope()).isEqualTo(ShareScope.LINK);
            assertThat(result.getLinkRole()).isEqualTo(Role.VIEWER);
        }

        @Test
        @DisplayName("LINK 전환은 조상을 건드리지 않는다 (restrictLinkedAncestors는 RESTRICTED 분기 전용)")
        void neverTouchesAncestors() {
            givenFile(makeFile());
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.LINK));

            then(fileAccessGuard).should(never()).ancestorDirectories(any());
            then(saveFilePort).should(times(1)).saveFile(any(File.class));
        }
    }

    @Nested
    @DisplayName("LINK 파일을 RESTRICTED로 되돌릴 때")
    class WhenSwitchingToRestricted {

        @Test
        void clearsTheScope() {
            File linked = makeFile();
            linked.enableLinkSharing();
            givenFile(linked);
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            File result = updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            assertThat(result.getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
            assertThat(result.getLinkRole()).isNull();
        }

        // 범위 변경은 이메일 초대를 건드리지 않아 서비스에 FileShare port가 없다
    }

    @Nested
    @DisplayName("LINK 디렉토리를 RESTRICTED로 되돌릴 때")
    class WhenRestrictingALinkedDirectory {

        private final UUID namespaceId = UUID.randomUUID();

        private File makeLinkedDirectory() {
            File directory = File.withId(new FileId(fileId), new NamespaceId(namespaceId),
                    "a", "/", new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, true);
            directory.enableLinkSharing();
            return directory;
        }

        @Test
        void turnsOffADescendantsOwnIndependentLinkToo() {
            File directory = makeLinkedDirectory();
            givenFile(directory);
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should().restrictLinkedSubtree(new NamespaceId(namespaceId), "/a");
        }

        @Test
        void doesNotSweepWhenTheDirectoryWasAlreadyRestricted() {
            // 바뀐 것이 없을 때 하위를 제한하면 하위의 링크 공유가 사라진다
            File directory = File.withId(new FileId(fileId), new NamespaceId(namespaceId),
                    "a", "/", new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, true);
            givenFile(directory);
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should(never()).restrictLinkedSubtree(any(), any());
        }

        @Test
        void leavesDescendantsAloneWhenRestrictingAPlainFile() {
            File linkedFile = makeFile();
            linkedFile.enableLinkSharing();
            givenFile(linkedFile);
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should(never()).restrictLinkedSubtree(any(), any());
        }
    }

    @Nested
    @DisplayName("조상 폴더가 LINK로 공유 중인 파일을 RESTRICTED로 바꿀 때")
    class WhenAnAncestorIsStillLinkShared {

        private final UUID namespaceId = UUID.randomUUID();

        private File makeLinkedAncestor(String name, String path) {
            File ancestor = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceId),
                    name, path, new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, true);
            ancestor.enableLinkSharing();
            return ancestor;
        }

        @Test
        void restrictsTheAncestorToo() {
            // 조상이 LINK로 남으면 응답은 RESTRICTED인데 파일은 계속 공개된다
            File linkedFile = makeFile();
            linkedFile.enableLinkSharing();
            File ancestor = makeLinkedAncestor("a", "/");
            givenFile(linkedFile);
            given(fileAccessGuard.ancestorDirectories(linkedFile)).willReturn(List.of(ancestor));
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            assertThat(ancestor.getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
            assertThat(ancestor.getLinkRole()).isNull();
            then(saveFilePort).should().saveFile(ancestor);
        }

        @Test
        void sweepsTheAncestorsOwnSubtreeToo() {
            // 자체 링크가 있는 형제 파일도 함께 비공개가 돼야 한다
            File linkedFile = makeFile();
            linkedFile.enableLinkSharing();
            File ancestor = makeLinkedAncestor("a", "/");
            givenFile(linkedFile);
            given(fileAccessGuard.ancestorDirectories(linkedFile)).willReturn(List.of(ancestor));
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should().restrictLinkedSubtree(new NamespaceId(namespaceId), "/a");
        }

        @Test
        void sweepsOnlyTheRootMostLinkedAncestorsSubtree() {
            // 위쪽 g를 제한하면 p의 하위까지 포함되므로 p를 다시 처리하면 안 된다
            File linkedFile = makeFile();
            linkedFile.enableLinkSharing();
            File grandParent = makeLinkedAncestor("g", "/");
            File parent = makeLinkedAncestor("p", "/g");
            givenFile(linkedFile);
            given(fileAccessGuard.ancestorDirectories(linkedFile)).willReturn(List.of(grandParent, parent));
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should(times(1)).restrictLinkedSubtree(any(), any());
            then(saveFilePort).should().restrictLinkedSubtree(new NamespaceId(namespaceId), "/g");
            then(saveFilePort).should(never()).saveFile(parent);
        }

        @Test
        void cleansTheAncestorEvenWhenTheFileWasAlreadyRestricted() {
            // 파일은 바뀌지 않아도 조상 확인은 실행돼야 한다
            File alreadyRestricted = makeFile();
            File ancestor = makeLinkedAncestor("a", "/");
            givenFile(alreadyRestricted);
            given(fileAccessGuard.ancestorDirectories(alreadyRestricted)).willReturn(List.of(ancestor));
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            assertThat(ancestor.getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
            then(saveFilePort).should().saveFile(ancestor);
        }

        @Test
        void savesNothingExtraWhenNoAncestorIsLinkShared() {
            File alreadyRestricted = makeFile();
            File plainAncestor = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceId),
                    "a", "/", new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, true);
            givenFile(alreadyRestricted);
            given(fileAccessGuard.ancestorDirectories(alreadyRestricted)).willReturn(List.of(plainAncestor));
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> inv.getArgument(0));

            updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED));

            then(saveFilePort).should(times(1)).saveFile(any(File.class));
            then(saveFilePort).should().saveFile(alreadyRestricted);
        }
    }

    @Nested
    @DisplayName("LINK 전환 요청의 역할이 유효하지 않을 때")
    class WhenLinkRoleIsInvalid {

        @Test
        void throwsInvalidLinkRoleWhenRoleIsMissing() {
            givenFile(makeFile());

            Throwable thrown = catchThrowable(
                    () -> updateFileScopeService.updateFileScope(command(ShareScope.LINK, null)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.INVALID_LINK_ROLE);
            then(saveFilePort).shouldHaveNoInteractions();
        }

        @Test
        void throwsInvalidLinkRoleWhenRoleIsEditor() {
            givenFile(makeFile());

            Throwable thrown = catchThrowable(
                    () -> updateFileScopeService.updateFileScope(command(ShareScope.LINK, Role.EDITOR)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.INVALID_LINK_ROLE);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("호출자가 파일 소유자가 아닐 때")
    class WhenCallerIsNotOwner {

        @Test
        void throwsFileAccessDenied() {
            givenFile(makeFile());
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requireOwner(any(File.class), eq(new CallerId(ownerId)));

            Throwable thrown = catchThrowable(() -> updateFileScopeService.updateFileScope(command(ShareScope.LINK)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("휴지통에 있거나 영구 삭제된 항목일 때")
    class WhenFileIsRemoved {

        @ParameterizedTest
        @EnumSource(value = FileStatus.class, names = {"TRASHED", "DELETED"})
        @DisplayName("휴지통의 링크 폴더를 끄지 못하므로 범위 변경을 거절한다")
        void rejectsTheChange(FileStatus status) {
            givenFile(File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
                    "report.pdf", "/1", new FileOwnerId(ownerId), null, null, status, false));

            Throwable thrown = catchThrowable(
                    () -> updateFileScopeService.updateFileScope(command(ShareScope.RESTRICTED)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_DELETED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.findById(new FileId(fileId))).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> updateFileScopeService.updateFileScope(command(ShareScope.LINK)));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
        }
    }
}
