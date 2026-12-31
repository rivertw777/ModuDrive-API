package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.storage.application.port.in.command.PublicDownloadFileCommand;
import com.moduDrive.storage.application.port.out.DownloadQuotaPort;
import com.moduDrive.storage.application.port.out.GetFileVersionPort;
import com.moduDrive.storage.application.port.out.RetrieveBlocksPort;
import com.moduDrive.storage.domain.vo.PublicFileId;
import com.moduDrive.storage.exception.StorageExceptionCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.IntStream;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.never;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class PublicDownloadFileServiceTest {

    @Mock private GetFileVersionPort getFileVersionPort;
    @Mock private RetrieveBlocksPort retrieveBlocksPort;
    @Mock private DownloadQuotaPort downloadQuotaPort;
    private PublicDownloadFileService publicDownloadFileService;

    @BeforeEach
    void setUp() {
        publicDownloadFileService = new PublicDownloadFileService(getFileVersionPort, retrieveBlocksPort, downloadQuotaPort, 4 * 1024 * 1024);
    }

    private final String fileId = UUID.randomUUID().toString();
    private final String key = UUID.randomUUID().toString();

    private PublicDownloadFileCommand command() {
        return new PublicDownloadFileCommand(new PublicFileId(fileId), key);
    }

    private PublicDownloadFileCommand keylessCommand() {
        return new PublicDownloadFileCommand(new PublicFileId(fileId), null);
    }

    @Nested
    @DisplayName("fileId/key가 공개 파일을 가리킬 때")
    class WhenKeyResolves {

        @Test
        void returnsAssembledBytes() {
            given(getFileVersionPort.getPublicVersion(fileId, key))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            byte[] result = publicDownloadFileService.downloadPublic(command());

            assertThat(new String(result)).isEqualTo("hello world");
        }
    }

    @Nested
    @DisplayName("key가 더 이상 유효하지 않을 때")
    class WhenKeyIsRejected {

        @Test
        void propagatesNotFoundWithoutTouchingStorage() {
            willThrow(new BusinessException(StorageExceptionCase.FILE_NOT_FOUND_IN_STORAGE))
                    .given(getFileVersionPort).getPublicVersion(fileId, key);

            Throwable thrown = catchThrowable(
                    () -> publicDownloadFileService.downloadPublic(command()));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(StorageExceptionCase.FILE_NOT_FOUND_IN_STORAGE);
            then(retrieveBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("형식이 틀린 파일 id로 구간을 요청해도 없는 파일로 답한다")
        void answersNotFoundForAMalformedFileIdOnARangeRequest() {
            willThrow(new BusinessException(StorageExceptionCase.FILE_NOT_FOUND_IN_STORAGE))
                    .given(getFileVersionPort).getPublicVersion("not-a-uuid", null);

            Throwable thrown = catchThrowable(() -> publicDownloadFileService.viewPublicRange(
                    new PublicDownloadFileCommand(new PublicFileId("not-a-uuid"), null), 0, null));

            assertThat(thrown).isInstanceOf(BusinessException.class);
        }
    }

    @Nested
    @DisplayName("공개 인라인 미리보기(view)로 요청할 때")
    class WhenRequestedAsPublicInlinePreview {

        @Test
        void alsoMetersTheQuotaSoTheViewRouteCannotBypassTheLimit() {
            given(getFileVersionPort.getPublicVersion(fileId, key))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(1), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList())).willReturn(List.of("data".getBytes()));

            publicDownloadFileService.downloadPublic(command());

            then(downloadQuotaPort).should().checkWithinQuota("public:" + fileId, "files/abc/xyz");
            then(downloadQuotaPort).should().recordUsage("public:" + fileId, "files/abc/xyz", 4L);
        }

        @Test
        @DisplayName("key 없이(LINK 스코프) 미리보기해도 같은 방식으로 계량한다")
        void alsoMetersAKeylessPreview() {
            given(getFileVersionPort.getPublicVersion(fileId, null))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(1), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList())).willReturn(List.of("data".getBytes()));

            publicDownloadFileService.downloadPublic(new PublicDownloadFileCommand(
                    new PublicFileId(fileId), null));

            then(downloadQuotaPort).should().checkWithinQuota("public:" + fileId, "files/abc/xyz");
            then(downloadQuotaPort).should().recordUsage("public:" + fileId, "files/abc/xyz", 4L);
        }
    }

    @Nested
    @DisplayName("fileId가 공유 폴더 하위의 파일일 때")
    class WhenFileIsUnderASharedFolder {

        @Test
        void resolvesItThroughTheSameKeyedLookup() {
            given(getFileVersionPort.getPublicVersion(fileId, key))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            byte[] result = publicDownloadFileService.downloadPublic(command());

            assertThat(new String(result)).isEqualTo("hello world");
        }
    }

    @Nested
    @DisplayName("key 없이(LINK 스코프) 공개 다운로드를 요청할 때")
    class WhenKeyIsAbsentBecauseTheFileIsLinkShared {

        @Test
        void meterQuotaByFileIdInsteadOfCrashing() {
            given(getFileVersionPort.getPublicVersion(fileId, null))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            byte[] result = publicDownloadFileService.downloadPublic(keylessCommand());

            assertThat(new String(result)).isEqualTo("hello world");
            then(downloadQuotaPort).should().checkWithinQuota("public:" + fileId, "files/abc/xyz");
            then(downloadQuotaPort).should().recordUsage(eq("public:" + fileId), eq("files/abc/xyz"), anyLong());
        }

        @Test
        @DisplayName("빈 문자열 key도 keyless와 동일하게 취급한다")
        void treatsABlankKeyTheSameAsNoKey() {
            given(getFileVersionPort.getPublicVersion(fileId, ""))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            publicDownloadFileService.downloadPublic(new PublicDownloadFileCommand(
                    new PublicFileId(fileId), ""));

            then(downloadQuotaPort).should().checkWithinQuota("public:" + fileId, "files/abc/xyz");
            then(downloadQuotaPort).should().recordUsage(eq("public:" + fileId), eq("files/abc/xyz"), anyLong());
            then(downloadQuotaPort).shouldHaveNoMoreInteractions();
        }
    }

    @Nested
    @DisplayName("파일이 LINK 스코프라 key가 실제로는 인가에 쓰이지 않을 때")
    class WhenAKeyIsPresentButNeverActuallyAuthorized {

        @Test
        @DisplayName("형식만 맞는 key를 매번 다르게 보내도 같은 파일 버킷으로 계량한다")
        void doesNotMeterByAnArbitraryKeyEvenWhenOnePresent() {
            // LINK 공유 파일은 file-service가 key를 확인하지 않아, key로 세면 임의의 key마다 새 한도가 생긴다
            String someUnrelatedKey = UUID.randomUUID().toString();
            given(getFileVersionPort.getPublicVersion(fileId, someUnrelatedKey))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            publicDownloadFileService.downloadPublic(new PublicDownloadFileCommand(
                    new PublicFileId(fileId), someUnrelatedKey));

            then(downloadQuotaPort).should().checkWithinQuota("public:" + fileId, "files/abc/xyz");
        }
    }

    @Nested
    @DisplayName("인라인 미리보기 요청의 파일이 용량 제한을 넘을 때")
    class WhenInlinePreviewExceedsTheSizeCap {

        @Test
        void rejectsBeforeFetchingAnyBlocks() {
            given(getFileVersionPort.getPublicVersion(fileId, key))
                    .willReturn(new GetFileVersionPort.VersionLocation("files/abc/xyz", keys(30), 0));

            Throwable thrown = catchThrowable(() ->
                    publicDownloadFileService.downloadPublic(command()));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(StorageExceptionCase.PREVIEW_TOO_LARGE);
            then(retrieveBlocksPort).shouldHaveNoInteractions();
        }
    }

    private static List<String> keys(int count) {
        return IntStream.range(0, count).mapToObj(i -> "blocks/owner/h" + i).toList();
    }
}
