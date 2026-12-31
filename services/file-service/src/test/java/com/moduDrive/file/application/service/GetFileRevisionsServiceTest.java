package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.GetFileRevisionsCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.FileVersion.*;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import com.moduDrive.file.exception.FileExceptionCase;
import com.moduDrive.file.fixture.FileVersionTestFixture;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.moduDrive.file.domain.model.Permission;

import static org.mockito.BDDMockito.willThrow;

import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class GetFileRevisionsServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private FindFileVersionsPort findFileVersionsPort;
    @Mock private FileAccessGuard fileAccessGuard;
    @InjectMocks private GetFileRevisionsService getFileRevisionsService;

    private final UUID fileId = UUID.randomUUID();
    private final UUID callerId = UUID.randomUUID();
    private final GetFileRevisionsCommand command = new GetFileRevisionsCommand(
            new FileId(fileId), new CallerId(callerId), new PageLimit(20));

    private final File file = File.withId(new FileId(fileId), new NamespaceId(UUID.randomUUID()),
            "report.pdf", "/1", new FileOwnerId(callerId),
            null, null, FileStatus.UPLOADED, false);

    @Nested
    @DisplayName("파일이 존재할 때")
    class WhenFileExists {

        @Test
        void returnsVersionList() {
            FileVersion v = FileVersionTestFixture.aVersion(UUID.randomUUID(), fileId, 512L);

            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            given(findFileVersionsPort.findByFileIdOrderByCreatedAtDesc(any(), eq(20))).willReturn(List.of(v));

            List<FileVersion> result = getFileRevisionsService.getFileRevisions(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFileId()).isEqualTo(fileId);
        }
    }

    @Nested
    @DisplayName("파일이 없을 때")
    class WhenFileNotFound {

        @Test
        void throwsFileNotFound() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> getFileRevisionsService.getFileRevisions(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("호출자에게 접근 권한이 없을 때")
    class WhenCallerLacksAccess {

        @Test
        void throwsFileAccessDenied() {
            given(findFilePort.findById(command.getFileId())).willReturn(Optional.of(file));
            willThrow(new BusinessException(FileExceptionCase.FILE_ACCESS_DENIED))
                    .given(fileAccessGuard).requirePermission(any(File.class), eq(new CallerId(callerId)), eq(Permission.READ));

            Throwable thrown = catchThrowable(() -> getFileRevisionsService.getFileRevisions(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_ACCESS_DENIED);
            then(findFileVersionsPort).shouldHaveNoInteractions();
        }
    }
}
