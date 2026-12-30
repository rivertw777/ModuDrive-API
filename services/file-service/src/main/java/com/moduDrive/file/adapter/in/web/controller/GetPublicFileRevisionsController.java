package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FileVersionResponse;
import com.moduDrive.file.application.port.in.command.GetPublicFileRevisionsCommand;
import com.moduDrive.file.application.port.in.usecase.GetPublicFileRevisionsUseCase;
import com.moduDrive.file.domain.vo.PageLimit;
import com.moduDrive.file.domain.vo.PublicFileId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@WebAdapter
@RestController
@RequiredArgsConstructor
class GetPublicFileRevisionsController {

    private final GetPublicFileRevisionsUseCase getPublicFileRevisionsUseCase;

    @GetMapping("/internal/files/public/{fileId}/revisions")
    public ApiResponse<List<FileVersionResponse>> getPublicFileRevisions(
            @PathVariable String fileId,
            @RequestParam(required = false) String key,
            @RequestParam(defaultValue = "1") int limit) {
        List<FileVersionResponse> revisions = getPublicFileRevisionsUseCase
                .getPublicFileRevisions(new GetPublicFileRevisionsCommand(
                        new PublicFileId(fileId), key, new PageLimit(limit)))
                .stream()
                .map(FileVersionResponse::from)
                .toList();
        return ApiResponse.success(revisions);
    }
}
