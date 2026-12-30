package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FileVersionResponse;
import com.moduDrive.file.application.port.in.command.GetLatestFileVersionsCommand;
import com.moduDrive.file.application.port.in.command.RecordFileAccessCommand;
import com.moduDrive.file.application.port.in.usecase.GetLatestFileVersionsUseCase;
import com.moduDrive.file.application.port.in.usecase.RecordFileAccessUseCase;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** {@code callerId}는 원래 호출자이므로 다운로드 권한을 그대로 검사한다 */
@WebAdapter
@RestController
@RequiredArgsConstructor
class GetLatestFileVersionsController {

    private final GetLatestFileVersionsUseCase getLatestFileVersionsUseCase;
    private final RecordFileAccessUseCase recordFileAccessUseCase;

    @GetMapping("/internal/files/{fileId}/revisions")
    public ApiResponse<List<FileVersionResponse>> getLatestFileVersions(
            @PathVariable UUID fileId,
            @RequestParam("userId") UUID callerId,
            @RequestParam(defaultValue = "1") int limit,
            @RequestParam(defaultValue = "false") boolean markAccessed) {
        List<FileVersionResponse> revisions = getLatestFileVersionsUseCase
                .getLatestFileVersions(new GetLatestFileVersionsCommand(
                        new FileId(fileId), new PageLimit(limit), new CallerId(callerId)))
                .stream()
                .map(FileVersionResponse::from)
                .toList();

        if (markAccessed) {
            recordFileAccessUseCase.recordAccess(new RecordFileAccessCommand(
                    new CallerId(callerId), new FileId(fileId)));
        }
        return ApiResponse.success(revisions);
    }
}
