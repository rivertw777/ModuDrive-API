package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.storage.application.port.in.command.PublicDownloadFileCommand;
import com.moduDrive.storage.application.port.in.usecase.PublicDownloadFileUseCase;
import com.moduDrive.storage.application.port.in.usecase.RangeContent;
import com.moduDrive.storage.application.port.out.DownloadQuotaPort;
import com.moduDrive.storage.application.port.out.GetFileVersionPort;
import com.moduDrive.storage.application.port.out.RetrieveBlocksPort;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;
import java.util.UUID;

@UseCase
class PublicDownloadFileService implements PublicDownloadFileUseCase {

    private final GetFileVersionPort getFileVersionPort;
    private final RetrieveBlocksPort retrieveBlocksPort;
    private final DownloadQuotaPort downloadQuotaPort;
    private final int blockSize;

    PublicDownloadFileService(GetFileVersionPort getFileVersionPort,
                              RetrieveBlocksPort retrieveBlocksPort,
                              DownloadQuotaPort downloadQuotaPort,
                              @Value("${storage.block-size}") int blockSize) {
        this.getFileVersionPort = getFileVersionPort;
        this.retrieveBlocksPort = retrieveBlocksPort;
        this.downloadQuotaPort = downloadQuotaPort;
        this.blockSize = blockSize;
    }

    @Override
    public byte[] downloadPublic(PublicDownloadFileCommand command) {
        GetFileVersionPort.VersionLocation version = locate(command);
        BlockAssembler.requireWithinInlinePreviewLimit(version.blockKeys().size(), blockSize);
        String scope = quotaScope(command);
        downloadQuotaPort.checkWithinQuota(scope, version.versionKey());
        List<byte[]> blocks = retrieveBlocksPort.retrieveBlocks(version.blockKeys());
        byte[] assembled = BlockAssembler.assemble(blocks);
        downloadQuotaPort.recordUsage(scope, version.versionKey(), assembled.length);
        return assembled;
    }

    @Override
    public RangeContent viewPublicRange(PublicDownloadFileCommand command, long start, Long end) {
        // 형식이 틀린 파일 id를 file-service가 404로 답하도록 quotaScope보다 먼저 조회한다
        GetFileVersionPort.VersionLocation version = locate(command);
        return BlockAssembler.readRange(retrieveBlocksPort, downloadQuotaPort,
                quotaScope(command), version, blockSize, start, end);
    }

    private GetFileVersionPort.VersionLocation locate(PublicDownloadFileCommand command) {
        return getFileVersionPort.getPublicVersion(command.getFileId().value(), command.getKey());
    }

    /** {@code key}로 세면 임의의 key마다 새 한도가 생기므로 파일로 센다 */
    private static String quotaScope(PublicDownloadFileCommand command) {
        return "public:" + UUID.fromString(command.getFileId().value());
    }
}
