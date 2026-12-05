package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FileVersionResponse;
import com.moduDrive.file.application.port.in.command.GetLatestFileVersionsCommand;
import com.moduDrive.file.application.port.in.command.RecordFileAccessCommand;
import com.moduDrive.file.application.port.in.usecase.GetLatestFileVersionsUseCase;
import com.moduDrive.file.application.port.in.usecase.RecordFileAccessUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Internal. {@code userId} is the original caller, so the DOWNLOAD check still runs. */
@WebAdapter
@RestController
@RequiredArgsConstructor
class GetLatestFileVersionsController {

    private final GetLatestFileVersionsUseCase getLatestFileVersionsUseCase;
    private final RecordFileAccessUseCase recordFileAccessUseCase;

    @GetMapping("/internal/files/{fileId}/revisions")
    public ApiResponse<List<FileVersionResponse>> getLatestFileVersions(
            @PathVariable UUID fileId,
            @RequestParam UUID userId,
            @RequestParam(defaultValue = "1") int limit,
            @RequestParam(defaultValue = "false") boolean markAccessed) {
        List<FileVersionResponse> revisions = getLatestFileVersionsUseCase
                .getLatestFileVersions(new GetLatestFileVersionsCommand(fileId, limit, userId))
                .stream()
                .map(FileVersionResponse::from)
                .toList();

        if (markAccessed) {
            recordFileAccessUseCase.recordAccess(new RecordFileAccessCommand(userId, fileId));
        }
        return ApiResponse.success(revisions);
    }
}
