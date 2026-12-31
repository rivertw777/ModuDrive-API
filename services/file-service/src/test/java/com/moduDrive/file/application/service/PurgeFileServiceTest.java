package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.PurgeFileCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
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
class PurgeFileServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private FileAccessGuard fileAccessGuard;
    @Mock private FilePurger filePurger;
    @InjectMocks private PurgeFileService purgeFileService;

    private final UUID fileId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final PurgeFileCommand command = new PurgeFileCommand(new FileId(fileId), new CallerId(callerId));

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
        void purgesFile() {
            File file = makeFile(FileStatus.TRASHED);
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));

            purgeFileService.purgeFile(command);

            then(filePurger).should().purgeRoot(file, callerId);
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> purgeFileService.purgeFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
            then(filePurger).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 휴지통에 있는 상태가 아닐 때")
    class WhenFileNotDeleted {

        @Test
        @DisplayName("한 번도 휴지통에 간 적 없으면 (UPLOADED)")
        void throwsFileNotDeletedWhenLive() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.UPLOADED)));

            Throwable thrown = catchThrowable(() -> purgeFileService.purgeFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_DELETED);
            then(filePurger).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("이미 퍼지됐으면 (DELETED) 다시 퍼지할 수 없다")
        void throwsFileNotDeletedWhenAlreadyPurged() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.DELETED)));

            Throwable thrown = catchThrowable(() -> purgeFileService.purgeFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_DELETED);
            then(filePurger).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("폴더에 딸려 버려진 항목일 때")
    class WhenTheFileWasTrashedWithItsFolder {

        @Test
        void throwsTrashedWithParent() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.TRASHED)));
            willThrow(new BusinessException(FileExceptionCase.TRASHED_WITH_PARENT))
                    .given(fileAccessGuard).requireTrashRoot(any(File.class));

            Throwable thrown = catchThrowable(() -> purgeFileService.purgeFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.TRASHED_WITH_PARENT);
            then(filePurger).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("호출자에게 접근 권한이 없을 때")
    class WhenCallerLacksAccess {

        @Test
        void throwsFileAccessDenied() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(makeFile(FileStatus.DELETED)));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requireOwner(any(File.class), eq(new CallerId(callerId)));

            Throwable thrown = catchThrowable(() -> purgeFileService.purgeFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(filePurger).shouldHaveNoInteractions();
        }
    }
}
