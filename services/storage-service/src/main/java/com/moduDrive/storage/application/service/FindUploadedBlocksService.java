package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.storage.application.port.in.usecase.FindUploadedBlocksUseCase;
import com.moduDrive.storage.application.port.out.FindScheduledUploadsPort;
import com.moduDrive.storage.application.port.out.FindUploadedBlocksPort;
import com.moduDrive.storage.domain.model.Blocks;
import com.moduDrive.storage.exception.StorageExceptionCase;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 이미 있는 블록의 PUT은 거절돼 수정 시각이 바뀌지 않으므로, 최근 업로드인지는 URL 서명 시각으로 본다 */
@UseCase
@RequiredArgsConstructor
class FindUploadedBlocksService implements FindUploadedBlocksUseCase {

    private final FindScheduledUploadsPort findScheduledUploadsPort;
    private final FindUploadedBlocksPort findUploadedBlocksPort;

    @Override
    public Map<String, Integer> findUploadedBlocks(UUID ownerId, List<String> hashes) {
        if (!hashes.stream().allMatch(Blocks::isHash)) {
            throw new BusinessException(StorageExceptionCase.INVALID_BLOCK);
        }
        Set<String> fresh = findScheduledUploadsPort.findScheduledSince(ownerId, hashes, Instant.now().minus(Blocks.UPLOAD_TTL));
        return fresh.isEmpty() ? Map.of() : findUploadedBlocksPort.findUploaded(ownerId, fresh);
    }
}
