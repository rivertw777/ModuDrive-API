package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.RestoreFileCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.vo.CallerId;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.BDDMockito.then;


import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class RestoreFileServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private DirectoryCascader directoryCascader;
    @Mock private FileAccessGuard fileAccessGuard;
    @Mock private TrashRoots trashRoots;
    @Mock private FavoriteEnricher favoriteEnricher;
    @InjectMocks private RestoreFileService restoreFileService;

    @BeforeEach
    void stubCollaborators() {
        lenient().when(favoriteEnricher.withFavorite(any(), any())).thenAnswer(inv -> inv.getArgument(1));
        lenient().when(trashRoots.isRoot(any())).thenReturn(true);
    }

    private final UUID fileId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final RestoreFileCommand command = new RestoreFileCommand(new FileId(fileId), new CallerId(callerId));

    private File makeFile(FileStatus status) {
        return makeFile(status, false);
    }

    private File makeFile(FileStatus status, boolean isDirectory) {
        return File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
                "report.pdf", "/1/docs",
                new FileOwnerId(callerId), null, null, status, isDirectory);
    }

    @Nested
    @DisplayName("파일이 휴지통에 있을 때 (TRASHED)")
    class WhenFileIsDeleted {

        @Test
        void restoresFile() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.TRASHED)));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            File result = restoreFileService.restoreFile(command);

            assertThat(result.getStatus()).isEqualTo(FileStatus.UPLOADED);
            assertThat(result.getTrashedAt()).isNull();
            then(saveFilePort).should().saveFile(any(File.class));
            then(directoryCascader).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("상위 폴더가 휴지통에 있을 때")
    class WhenTheParentFolderIsInTheTrash {

        @Test
        void throwsParentInTrash() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.TRASHED)));
            given(trashRoots.isRoot(any(File.class))).willReturn(false);

            Throwable thrown = catchThrowable(() -> restoreFileService.restoreFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.PARENT_IN_TRASH);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("복원 대상이 디렉토리일 때")
    class WhenFileIsDirectory {

        @Test
        void cascadesRestoreToDescendants() {
            LocalDateTime trashedAt = LocalDateTime.of(2026, 10, 1, 9, 0);
            File directory = makeFile(FileStatus.TRASHED, true);
            directory.markTrashedAt(trashedAt);
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(directory));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            restoreFileService.restoreFile(command);

            then(directoryCascader).should().restore(any(), eq("/1/docs/report.pdf"), eq(trashedAt));
        }
    }

    @Nested
    @DisplayName("파일이 purge된 tombstone일 때 (DELETED)")
    class WhenFileIsATombstone {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.DELETED)));

            Throwable thrown = catchThrowable(() -> restoreFileService.restoreFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> restoreFileService.restoreFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 삭제된 상태가 아닐 때")
    class WhenFileNotDeleted {

        @Test
        void throwsFileNotDeleted() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.UPLOADED)));

            Throwable thrown = catchThrowable(() -> restoreFileService.restoreFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_DELETED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("호출자에게 접근 권한이 없을 때")
    class WhenCallerLacksAccess {

        @Test
        void throwsFileAccessDenied() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.DELETED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requireOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> restoreFileService.restoreFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }
}
