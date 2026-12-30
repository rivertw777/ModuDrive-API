package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.DeleteFileCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.exception.FileExceptionCase;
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
import static org.mockito.BDDMockito.then;


import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class DeleteFileServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private DirectoryCascader directoryCascader;
    @Mock private FileAccessGuard fileAccessGuard;
    @InjectMocks private DeleteFileService deleteFileService;

    private final UUID fileId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final DeleteFileCommand command = new DeleteFileCommand(new FileId(fileId), new CallerId(callerId));

    private File makeFile(FileStatus status) {
        return makeFile(status, false);
    }

    private File makeFile(FileStatus status, boolean isDirectory) {
        return File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
                "report.pdf", "/1/docs",
                new FileOwnerId(callerId), null, null, status, isDirectory);
    }

    @Nested
    @DisplayName("파일이 UPLOADED 상태일 때")
    class WhenFileIsUploaded {

        @Test
        void softDeletesFileAndStampsTrashedAt() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.UPLOADED)));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            deleteFileService.deleteFile(command);

            org.mockito.ArgumentCaptor<File> saved = org.mockito.ArgumentCaptor.forClass(File.class);
            then(saveFilePort).should().saveFile(saved.capture());
            assertThat(saved.getValue().getStatus()).isEqualTo(FileStatus.TRASHED);
            assertThat(saved.getValue().getTrashedAt()).isNotNull();
            then(directoryCascader).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("삭제 대상이 디렉토리일 때")
    class WhenFileIsDirectory {

        @Test
        void cascadesSoftDeleteWithTheSameTrashedAtAsTheRoot() {
            given(findFilePort.lockById(command.getFileId()))
                    .willReturn(Optional.of(makeFile(FileStatus.UPLOADED, true)));
            given(saveFilePort.saveFile(any())).willAnswer(inv -> inv.getArgument(0));

            deleteFileService.deleteFile(command);

            org.mockito.ArgumentCaptor<File> rootSaved = org.mockito.ArgumentCaptor.forClass(File.class);
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> cascadeTrashedAt =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            then(saveFilePort).should().saveFile(rootSaved.capture());
            then(directoryCascader).should()
                    .softDelete(any(), eq("/1/docs/report.pdf"), cascadeTrashedAt.capture());
            // 하위까지 같은 시각이어야 DirectoryCascader.purge가 같은 경로의 나중 파일과 구분한다
            assertThat(cascadeTrashedAt.getValue()).isEqualTo(rootSaved.getValue().getTrashedAt());
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> deleteFileService.deleteFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("파일이 이미 휴지통에 있거나 퍼지된 상태일 때")
    class WhenFileAlreadyDeleted {

        @Test
        @DisplayName("이미 휴지통에 있으면 (TRASHED) 다시 휴지통으로 보낼 수 없다")
        void throwsFileAlreadyDeletedWhenTrashed() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.TRASHED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED))
                    .given(fileAccessGuard).requireActiveOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> deleteFileService.deleteFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_DELETED);
            then(saveFilePort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("이미 퍼지됐으면 (DELETED) 다시 휴지통으로 보낼 수 없다")
        void throwsFileAlreadyDeletedWhenPurged() {
            given(findFilePort.lockById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.DELETED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ALREADY_DELETED))
                    .given(fileAccessGuard).requireActiveOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> deleteFileService.deleteFile(command));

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

            Throwable thrown = catchThrowable(() -> deleteFileService.deleteFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }
}
