package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.RevokeFileShareCommand;
import com.moduDrive.file.application.port.out.DeleteFileSharePort;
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
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.assertArg;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class RevokeFileShareServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private FindFileSharePort findFileSharePort;
    @Mock private DeleteFileSharePort deleteFileSharePort;
    @Mock private FindMemberByIdPort findMemberByIdPort;
    @Mock private FileAccessGuard fileAccessGuard;
    @InjectMocks private RevokeFileShareService revokeFileShareService;

    private final UUID fileId = UUID.randomUUID();
    private final UUID shareId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID granteeId = UUID.randomUUID();
    private final RevokeFileShareCommand command = new RevokeFileShareCommand(fileId, shareId, ownerId);

    private final File file = File.withId(new FileId(fileId), new FileNamespaceId(UUID.randomUUID()),
            new FileName("report.pdf"), new FilePath("/1"), new FileOwnerId(ownerId),
            null, null, FileStatus.UPLOADED, new FileIsDirectory(false));

    private FileShare share(UUID belongsToFileId) {
        return share(belongsToFileId, Role.VIEWER);
    }

    private FileShare share(UUID belongsToFileId, Role role) {
        return share(belongsToFileId, role, granteeId);
    }

    private FileShare share(UUID belongsToFileId, Role role, UUID grantee) {
        return FileShare.withId(new FileShareId(shareId), new FileShareFileId(belongsToFileId),
                new FileShareOwnerId(ownerId), new FileShareSharedWithUserId(grantee),
                new FileShareRole(role));
    }

    private FileShare guestInviteOn(UUID onFileId, UUID inviteId, String email) {
        return FileShare.withId(new FileShareId(inviteId), new FileShareFileId(onFileId),
                new FileShareOwnerId(ownerId), null, new FileShareRole(Role.EDITOR), UUID.randomUUID(), email, null);
    }

    private void thenDeletes(UUID... shareIds) {
        then(deleteFileSharePort).should().deleteFileShares(assertArg(ids -> assertThat(ids)
                .extracting(FileShareId::value).containsExactlyInAnyOrder(shareIds)));
    }

    @Nested
    @DisplayName("소유자가 자기 파일의 공유를 해제할 때")
    class WhenOwnerRevokesOwnFileShare {

        @Test
        void deletesShare() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of());

            revokeFileShareService.revokeFileShare(command);

            then(deleteFileSharePort).should().deleteFileShares(List.of(new FileShareId(shareId)));
        }
    }

    @Nested
    @DisplayName("같은 사람이 조상 폴더에도 공유를 가지고 있을 때")
    class WhenTheSameGranteeAlsoHasAnAncestorGrant {

        private File directory(String name, String path) {
            return File.withId(new FileId(UUID.randomUUID()), new FileNamespaceId(UUID.randomUUID()),
                    new FileName(name), new FilePath(path), new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, new FileIsDirectory(true));
        }

        private FileShare grantOn(UUID onFileId, UUID grantShareId, Role role) {
            return FileShare.withId(new FileShareId(grantShareId), new FileShareFileId(onFileId),
                    new FileShareOwnerId(ownerId), new FileShareSharedWithUserId(granteeId),
                    new FileShareRole(role));
        }

        @Test
        void deletesTheAncestorGrantTooSoTheGranteeIsNotPromoted() {
            // 직접 공유만 지우면 상위 폴더의 EDITOR가 드러난다
            File parent = directory("projects", "/");
            UUID parentShareId = UUID.randomUUID();
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId()))
                    .willReturn(Optional.of(share(fileId, Role.VIEWER)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(parent.getId()))))
                    .willReturn(List.of(grantOn(parent.getId(), parentShareId, Role.EDITOR)));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(parentShareId, shareId);
            then(findMemberByIdPort).shouldHaveNoInteractions();
        }

        @Test
        void deletesEveryAncestorGrantNotJustTheNearest() {
            // 조상 하나만 남아도 다시 접근할 수 있어 첫 번째에서 멈추면 안 된다
            File grandParent = directory("work", "/");
            File parent = directory("projects", "/work");
            UUID grandParentShareId = UUID.randomUUID();
            UUID parentShareId = UUID.randomUUID();
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(grandParent, parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(grandParent.getId()), new FileId(parent.getId()))))
                    .willReturn(List.of(grantOn(grandParent.getId(), grandParentShareId, Role.VIEWER), grantOn(parent.getId(), parentShareId, Role.EDITOR)));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(grandParentShareId, parentShareId, shareId);
            then(findMemberByIdPort).shouldHaveNoInteractions();
        }

        @Test
        void deletesAPendingGuestsAncestorInviteByEmail() {
            // 수락하지 않은 초대에는 회원 id가 없어 이메일로 찾아야 한다
            File parent = directory("projects", "/");
            UUID parentShareId = UUID.randomUUID();
            FileShare pendingGuestShare = FileShare.withId(new FileShareId(shareId),
                    new FileShareFileId(fileId), new FileShareOwnerId(ownerId), null,
                    new FileShareRole(Role.VIEWER), UUID.randomUUID(), "guest@example.com", null);
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(pendingGuestShare));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(parent.getId()))))
                    .willReturn(List.of(guestInviteOn(parent.getId(), parentShareId, "guest@example.com")));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(parentShareId, shareId);
            // 대기 중인 초대에는 회원 id가 없어 member-service를 부르지 않는다
            then(findMemberByIdPort).shouldHaveNoInteractions();
        }

        @Test
        void fallsBackToTheEmailWhenTheAncestorInviteWasNeverClaimed() {
            // 조상의 초대가 아직 대기 중이라 이메일을 member-service에서 가져와야 한다
            File parent = directory("projects", "/");
            UUID parentShareId = UUID.randomUUID();
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(parent.getId()))))
                    .willReturn(List.of(guestInviteOn(parent.getId(), parentShareId, "guest@example.com")));
            given(findMemberByIdPort.findMemberByIdOrUnknown(granteeId))
                    .willReturn(new MemberSummary("guest", "guest@example.com"));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(parentShareId, shareId);
        }

        @Test
        @DisplayName("member-service 조회가 실패해도 revoke 자체는 성공한다 (email fallback만 못 탐)")
        void stillRevokesWhenMemberLookupFails() {
            File parent = directory("projects", "/");
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(parent.getId()))))
                    .willReturn(List.of(guestInviteOn(parent.getId(), UUID.randomUUID(), "guest@example.com")));
            given(findMemberByIdPort.findMemberByIdOrUnknown(granteeId)).willReturn(FindMemberByIdPort.UNKNOWN_MEMBER);

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(shareId);
        }

        @Test
        @DisplayName("조상 여러 개가 아무것도 주지 않아도 member-service는 revoke당 최대 1번만 부른다 (조상 수만큼 왕복하면 안 됨)")
        void deletesNothingExtraWhenNoAncestorGrantsThemAnythingAndOnlyResolvesEmailOnce() {
            File grandParent = directory("work", "/");
            File parent = directory("projects", "/work");
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(grandParent, parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(grandParent.getId()), new FileId(parent.getId()))))
                    .willReturn(List.of(
                            guestInviteOn(grandParent.getId(), UUID.randomUUID(), "someone@example.com"),
                            guestInviteOn(parent.getId(), UUID.randomUUID(), "other@example.com")));
            given(findMemberByIdPort.findMemberByIdOrUnknown(granteeId))
                    .willReturn(new MemberSummary("river", "river@example.com"));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(shareId);
            then(findMemberByIdPort).should(times(1)).findMemberByIdOrUnknown(granteeId);
        }
    }

    @Nested
    @DisplayName("조상 폴더가 다른 사람에게만 공유되어 있을 때")
    class WhenAnAncestorGrantsSomeoneElse {

        @Test
        void leavesTheOtherGranteesAncestorGrantAlone() {
            // 한 사람을 해제해도 다른 사람의 공유는 남아야 한다
            File parent = File.withId(new FileId(UUID.randomUUID()), new FileNamespaceId(UUID.randomUUID()),
                    new FileName("projects"), new FilePath("/"), new FileOwnerId(ownerId),
                    null, null, FileStatus.UPLOADED, new FileIsDirectory(true));
            UUID someoneElsesShareId = UUID.randomUUID();
            FileShare someoneElsesGrant = FileShare.withId(new FileShareId(someoneElsesShareId),
                    new FileShareFileId(parent.getId()), new FileShareOwnerId(ownerId),
                    new FileShareSharedWithUserId(UUID.randomUUID()), new FileShareRole(Role.EDITOR));
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.of(share(fileId)));
            given(fileAccessGuard.ancestorDirectories(file)).willReturn(List.of(parent));
            given(findFileSharePort.findByFileIdIn(List.of(new FileId(parent.getId()))))
                    .willReturn(List.of(someoneElsesGrant));

            revokeFileShareService.revokeFileShare(command);

            thenDeletes(shareId);
        }
    }

    @Nested
    @DisplayName("이미 해제된 공유를 다시 해제 요청할 때")
    class WhenTheShareIsAlreadyGone {

        @Test
        void succeedsWithoutThrowing() {
            // 직접 공유와 상위 공유를 동시에 해제하면 행이 이미 없을 수 있다
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId())).willReturn(Optional.empty());

            revokeFileShareService.revokeFileShare(command);

            then(deleteFileSharePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("공유가 다른 파일에 속할 때")
    class WhenShareBelongsToAnotherFile {

        @Test
        void throwsFileShareNotFound() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileSharePort.findByShareId(command.getShareId()))
                    .willReturn(Optional.of(share(UUID.randomUUID())));

            Throwable thrown = catchThrowable(() -> revokeFileShareService.revokeFileShare(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_SHARE_NOT_FOUND);
            then(deleteFileSharePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("호출자가 파일 소유자가 아닐 때")
    class WhenCallerIsNotOwner {

        @Test
        void throwsFileAccessDenied() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requireOwner(any(File.class), eq(ownerId));

            Throwable thrown = catchThrowable(() -> revokeFileShareService.revokeFileShare(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(deleteFileSharePort).shouldHaveNoInteractions();
        }
    }
}
