package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.storage.application.port.in.usecase.OpenArchiveUseCase;
import com.moduDrive.storage.application.port.out.ArchiveRequest;
import com.moduDrive.storage.application.port.out.ArchiveTokenPort;
import com.moduDrive.storage.application.port.out.DownloadQuotaPort;
import com.moduDrive.storage.application.port.out.GetArchiveEntriesPort;
import com.moduDrive.storage.application.port.out.GetArchiveEntriesPort.ArchiveEntry;
import com.moduDrive.storage.application.port.out.RetrieveBlocksPort;
import com.moduDrive.storage.exception.StorageExceptionCase;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 준비한 뒤 해제된 권한이 반영되도록 항목을 다시 조회한다 */
@UseCase
@RequiredArgsConstructor
class OpenArchiveService implements OpenArchiveUseCase {

    private static final DateTimeFormatter ZIP_NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ArchiveTokenPort archiveTokenPort;
    private final GetArchiveEntriesPort getArchiveEntriesPort;
    private final RetrieveBlocksPort retrieveBlocksPort;
    private final DownloadQuotaPort downloadQuotaPort;

    @Override
    public Archive open(String token) {
        ArchiveRequest request = archiveTokenPort.redeem(token)
                .orElseThrow(() -> new BusinessException(StorageExceptionCase.ARCHIVE_TOKEN_INVALID));
        List<ArchiveEntry> entries = getArchiveEntriesPort.getArchiveEntries(request);
        // 폴더를 고르면 폴더 항목이 항상 있으므로, 항목이 파일 하나면 파일만 고른 것이다
        if (entries.size() == 1 && !entries.getFirst().isDirectory()) {
            ArchiveEntry file = entries.getFirst();

            Long length = file.fileSize() > 0 ? file.fileSize() : null;
            return new Archive(file.path(), "application/octet-stream", length, out -> writeFile(request, file, out));
        }
        return new Archive(zipName(entries), "application/zip", null, out -> write(request, entries, out));
    }

    private void writeFile(ArchiveRequest request, ArchiveEntry file, OutputStream out) {
        CountingOutputStream counting = new CountingOutputStream(out);
        try {
            retrieveBlocksPort.streamBlocks(file.blockKeys(), counting);
        } finally {
            downloadQuotaPort.recordUsage(request.quotaScope(file.fileId()), file.versionKey(), counting.count());
        }
    }

    private void write(ArchiveRequest request, List<ArchiveEntry> entries, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        // 저장된 파일은 대부분 이미 압축돼 있다
        zip.setLevel(Deflater.BEST_SPEED);
        for (ArchiveEntry entry : entries) {
            zip.putNextEntry(new ZipEntry(entry.path()));
            if (!entry.isDirectory()) {
                // 닫으면 아래의 zip까지 닫히므로 열어 둔다
                CountingOutputStream counting = new CountingOutputStream(zip);
                try {
                    retrieveBlocksPort.streamBlocks(entry.blockKeys(), counting);
                } finally {
                    downloadQuotaPort.recordUsage(request.quotaScope(entry.fileId()), entry.versionKey(), counting.count());
                }
            }
            zip.closeEntry();
        }
        // 응답 스트림은 컨테이너가 닫으므로 finish만 한다
        zip.finish();
    }

    static String zipName(List<ArchiveEntry> entries) {
        List<String> tops = entries.stream()
                .map(entry -> entry.path().split("/", 2)[0])
                .distinct()
                .toList();
        if (tops.size() == 1) {
            return tops.getFirst() + ".zip";
        }
        return "ModuDrive-" + LocalDateTime.now().format(ZIP_NAME_TIME) + ".zip";
    }
}
