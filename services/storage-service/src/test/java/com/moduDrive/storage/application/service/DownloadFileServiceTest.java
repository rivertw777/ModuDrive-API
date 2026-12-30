package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.storage.application.port.in.command.DownloadFileCommand;
import com.moduDrive.storage.application.port.in.usecase.RangeContent;
import com.moduDrive.storage.application.port.out.DownloadQuotaPort;
import com.moduDrive.storage.application.port.out.GetFileVersionPort;
import com.moduDrive.storage.application.port.out.GetFileVersionPort.VersionLocation;
import com.moduDrive.storage.application.port.out.RetrieveBlocksPort;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class DownloadFileServiceTest {

    @Mock private GetFileVersionPort getFileVersionPort;
    @Mock private RetrieveBlocksPort retrieveBlocksPort;
    @Mock private DownloadQuotaPort downloadQuotaPort;
    private DownloadFileService downloadFileService;

    @BeforeEach
    void setUp() {
        downloadFileService = new DownloadFileService(getFileVersionPort, retrieveBlocksPort, downloadQuotaPort, 4 * 1024 * 1024);
    }

    private final String fileId = UUID.randomUUID().toString();
    private final UUID userId = UUID.randomUUID();

    @Nested
    @DisplayName("파일 다운로드 성공 시")
    class WhenDownloadSucceeds {

        @Test
        void returnsAssembledBytes() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(2), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("hello ".getBytes(), "world".getBytes()));

            byte[] result = downloadFileService.download(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)));

            assertThat(new String(result)).isEqualTo("hello world");
        }

        @Test
        void assembleSingleBlockCorrectly() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(1), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList()))
                    .willReturn(List.of("data".getBytes()));

            byte[] result = downloadFileService.download(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)));

            assertThat(result).isEqualTo("data".getBytes());
        }
    }

    @Nested
    @DisplayName("인라인 미리보기(view)로 파일을 요청할 때")
    class WhenRequestedAsInlinePreview {

        @Test
        void alsoMetersTheQuotaByRealSizeSoItCannotBeUsedToBypassTheLimit() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(1), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList())).willReturn(List.of("data".getBytes()));

            downloadFileService.download(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)));

            then(downloadQuotaPort).should().checkWithinQuota(userId.toString(), "files/abc/xyz");
            then(downloadQuotaPort).should().recordUsage(userId.toString(), "files/abc/xyz", 4L);
        }

        @Test
        void marksTheFileAsRecentlyAccessed() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(1), 0));
            given(retrieveBlocksPort.retrieveBlocks(anyList())).willReturn(List.of("data".getBytes()));

            downloadFileService.download(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)));

            then(getFileVersionPort).should().getLatestVersion(new FileId(UUID.fromString(fileId)), new CallerId(userId));
        }

        @Test
        void rejectsWithoutFetchingBlocksWhenOverQuota() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(1), 0));
            willThrow(new BusinessException(StorageExceptionCase.DOWNLOAD_QUOTA_EXCEEDED))
                    .given(downloadQuotaPort).checkWithinQuota(anyString(), anyString());

            Throwable thrown = catchThrowable(() ->
                    downloadFileService.download(new DownloadFileCommand(
                            new FileId(UUID.fromString(fileId)), new CallerId(userId))));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(StorageExceptionCase.DOWNLOAD_QUOTA_EXCEEDED);
            then(retrieveBlocksPort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("인라인 미리보기 요청의 파일이 용량 제한을 넘을 때")
    class WhenInlinePreviewExceedsTheSizeCap {

        @Test
        void rejectsBeforeFetchingAnyBlocks() {
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(new VersionLocation("files/abc/xyz", keys(30), 0));

            Throwable thrown = catchThrowable(() ->
                    downloadFileService.download(new DownloadFileCommand(
                            new FileId(UUID.fromString(fileId)), new CallerId(userId))));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(StorageExceptionCase.PREVIEW_TOO_LARGE);
            then(retrieveBlocksPort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("Range로 미리보기할 때 (블록 크기 4, 파일 \"0123456789\")")
    class WhenViewingARange {

        private final VersionLocation version = new VersionLocation("v1", keys(3), 10);
        private DownloadFileService service;

        @BeforeEach
        void setUp() {
            service = new DownloadFileService(getFileVersionPort, retrieveBlocksPort, downloadQuotaPort, 4);
            given(getFileVersionPort.getLatestVersion(any(), any())).willReturn(version);
        }

        @Test
        void readsOnlyTheBlockCoveringTheRange() {
            given(retrieveBlocksPort.retrieveBlocks(List.of("blocks/owner/h1"))).willReturn(List.of("4567".getBytes()));

            RangeContent result = service.viewRange(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)), 5, 6L);

            assertThat(new String(result.data())).isEqualTo("56");
            assertThat(result.start()).isEqualTo(5);
            assertThat(result.totalLength()).isEqualTo(10);
            then(downloadQuotaPort).should().recordUsage(userId.toString(), "v1", 2);
        }

        @Test
        void capsAnOpenEndedRangeAtOneBlockOfBytes() {
            given(retrieveBlocksPort.retrieveBlocks(List.of("blocks/owner/h0", "blocks/owner/h1")))
                    .willReturn(List.of("0123".getBytes(), "4567".getBytes()));

            RangeContent result = service.viewRange(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)), 2, null);

            assertThat(new String(result.data())).isEqualTo("2345");
            assertThat(result.start()).isEqualTo(2);
        }

        @Test
        void clampsTheEndToTheLastByteOfTheFile() {
            given(retrieveBlocksPort.retrieveBlocks(List.of("blocks/owner/h2"))).willReturn(List.of("89".getBytes()));

            RangeContent result = service.viewRange(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)), 8, 100L);

            assertThat(new String(result.data())).isEqualTo("89");
        }

        @Test
        void fallsBackToTheWholeFileForAStartPastTheEnd() {
            given(retrieveBlocksPort.retrieveBlocks(keys(3)))
                    .willReturn(List.of("0123".getBytes(), "4567".getBytes(), "89".getBytes()));

            RangeContent result = service.viewRange(new DownloadFileCommand(
                    new FileId(UUID.fromString(fileId)), new CallerId(userId)), 10, null);

            assertThat(new String(result.data())).isEqualTo("0123456789");
            assertThat(result.start()).isZero();
        }

        @Test
        void fetchesNoBlocksWhenOverQuota() {
            willThrow(new BusinessException(StorageExceptionCase.DOWNLOAD_QUOTA_EXCEEDED))
                    .given(downloadQuotaPort).checkWithinQuota(anyString(), anyString());

            Throwable thrown = catchThrowable(() ->
                    service.viewRange(new DownloadFileCommand(
                            new FileId(UUID.fromString(fileId)), new CallerId(userId)), 0, null));

            assertThat(thrown).isInstanceOf(BusinessException.class);
            then(retrieveBlocksPort).shouldHaveNoInteractions();
        }
    }

    private static List<String> keys(int count) {
        return IntStream.range(0, count).mapToObj(i -> "blocks/owner/h" + i).toList();
    }
}
