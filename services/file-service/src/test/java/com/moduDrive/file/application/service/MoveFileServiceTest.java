package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.MoveFileCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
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
class MoveFileServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private DirectoryCascader directoryCascader;
    @Mock private FileAccessGuard fileAccessGuard;
    @Mock private FavoriteEnricher favoriteEnricher;
    @Mock private FindNamespacePort findNamespacePort;
    @Mock private TargetFolderLocker targetFolderLocker;
    @InjectMocks private MoveFileService moveFileService;

    @BeforeEach
    void stubCollaborators() {
        lenient().when(findNamespacePort.findByUserId(new NamespaceUserId(callerId))).thenReturn(Optional.of(
                Namespace.withId(new NamespaceId(UUID.randomUUID()), new NamespaceUserId(callerId), "/", 1L, 0L)));
        lenient().when(favoriteEnricher.withFavorite(any(), any())).thenAnswer(inv -> inv.getArgument(1));
    }

    private final UUID fileId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final MoveFileCommand command = new MoveFileCommand(
            new FileId(fileId), new CallerId(callerId), new FilePath("/1/archive"));

    private File makeFile(FileStatus status) {
        return makeFile(status, false);
    }

    private File makeFile(FileStatus status, boolean isDirectory) {
        return File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
                "report.pdf", "/1/docs",
                new FileOwnerId(callerId), null, null, status, isDirectory);
    }

    @Nested
    @DisplayName("파일이 존재할 때")
    class WhenFileExists {

        @Test
        void movesAndSavesFile() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.UPLOADED)));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            File result = moveFileService.moveFile(command);

            assertThat(result.getPath()).isEqualTo("/1/archive");
            then(saveFilePort).should().saveFile(any(File.class));
            then(directoryCascader).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("이동 대상이 디렉토리일 때")
    class WhenFileIsDirectory {

        @Test
        void cascadesDescendantPaths() {
            given(findFilePort.lockById(command.getFileId()))
                    .willReturn(Optional.of(makeFile(FileStatus.UPLOADED, true)));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            File result = moveFileService.moveFile(command);

            then(directoryCascader).should()
                    .movePath(any(), eq("/1/docs/report.pdf"), eq("/1/archive/report.pdf"));
        }

        @Test
        void rejectsMovingIntoOwnSubtree() {
            MoveFileCommand selfMove = new MoveFileCommand(
                    new FileId(fileId), new CallerId(callerId), new FilePath("/1/docs/report.pdf/nested"));
            given(findFilePort.lockById(selfMove.getFileId()))
                    .willReturn(Optional.of(makeFile(FileStatus.UPLOADED, true)));

            Throwable thrown = catchThrowable(() -> moveFileService.moveFile(selfMove));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.INVALID_MOVE_TARGET);
            then(saveFilePort).shouldHaveNoInteractions();
            then(directoryCascader).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("대상 폴더가 없거나 휴지통에 있을 때")
    class WhenTargetFolderIsNotActive {

        @Test
        void throwsDirectoryNotFound() {
            willThrow(new BusinessException(FileExceptionCase.DIRECTORY_NOT_FOUND))
                    .given(targetFolderLocker).lock(any(), eq(command.getPath()));

            Throwable thrown = catchThrowable(() -> moveFileService.moveFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.DIRECTORY_NOT_FOUND);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> moveFileService.moveFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 이미 삭제된 상태일 때")
    class WhenFileAlreadyDeleted {

        @Test
        void throwsFileAlreadyDeleted() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.TRASHED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED))
                    .given(fileAccessGuard).requireActiveOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> moveFileService.moveFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_DELETED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("호출자에게 접근 권한이 없을 때")
    class WhenCallerLacksAccess {

        @Test
        void throwsFileAccessDenied() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.UPLOADED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requireActiveOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> moveFileService.moveFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }
}
