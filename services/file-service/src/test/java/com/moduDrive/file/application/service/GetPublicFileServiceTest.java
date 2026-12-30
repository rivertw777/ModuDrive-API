package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.GetPublicFileCommand;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.vo.PublicFileId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

/** 토큰 검증은 {@link PublicFileResolverTest}가 맡고 여기서는 위임만 확인한다 */
@ExtendWith(MockitoExtension.class)
class GetPublicFileServiceTest {

    @Mock private PublicFileResolver publicFileResolver;
    @InjectMocks private GetPublicFileService getPublicFileService;

    private final String fileId = UUID.randomUUID().toString();
    private final String key = UUID.randomUUID().toString();
    private final GetPublicFileCommand command = new GetPublicFileCommand(new PublicFileId(fileId), key);

    @Nested
    @DisplayName("fileId/key가 공개 파일을 가리킬 때")
    class WhenTokenResolves {

        @Test
        void returnsTheResolvedFile() {
            File file = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
                    "report.pdf", "/1", new FileOwnerId(UUID.randomUUID()),
                    null, null, FileStatus.UPLOADED, false);
            given(publicFileResolver.resolve(fileId, key)).willReturn(file);

            assertThat(getPublicFileService.getPublicFile(command).getName()).isEqualTo("report.pdf");
        }
    }

    @Nested
    @DisplayName("key가 유효하지 않을 때")
    class WhenTokenIsRejected {

        @Test
        void propagatesFileNotFound() {
            willThrow(new BusinessException(FileExceptionCase.FILE_NOT_FOUND))
                    .given(publicFileResolver).resolve(fileId, key);

            Throwable thrown = catchThrowable(() -> getPublicFileService.getPublicFile(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.FILE_NOT_FOUND);
        }
    }
}
