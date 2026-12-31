package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.storage.application.port.in.command.PrepareArchiveCommand;
import com.moduDrive.storage.application.port.in.usecase.PrepareArchiveUseCase;
import com.moduDrive.storage.application.port.out.ArchiveRequest;
import com.moduDrive.storage.application.port.out.ArchiveTokenPort;
import com.moduDrive.storage.application.port.out.DownloadQuotaPort;
import com.moduDrive.storage.application.port.out.GetArchiveEntriesPort;
import com.moduDrive.storage.application.port.out.GetArchiveEntriesPort.ArchiveEntry;
import com.moduDrive.storage.domain.vo.FileId;
import lombok.RequiredArgsConstructor;

import java.util.List;

@UseCase
@RequiredArgsConstructor
class PrepareArchiveService implements PrepareArchiveUseCase {

    private final GetArchiveEntriesPort getArchiveEntriesPort;
    private final DownloadQuotaPort downloadQuotaPort;
    private final ArchiveTokenPort archiveTokenPort;

    @Override
    public String prepare(PrepareArchiveCommand command) {
        ArchiveRequest request = new ArchiveRequest(
                command.getCallerId() == null ? null : command.getCallerId().value(), command.getKey(),
                command.getFileIds().stream().map(FileId::value).toList());
        List<ArchiveEntry> files = getArchiveEntriesPort.getArchiveEntries(request).stream()
                .filter(entry -> !entry.isDirectory())
                .toList();
        // zip으로 한도를 우회하지 못하도록 단일 다운로드와 같은 카운터를 쓴다
        files.forEach(file -> downloadQuotaPort.checkWithinQuota(request.quotaScope(file.fileId()), file.versionKey()));
        return archiveTokenPort.issue(request);
    }
}
