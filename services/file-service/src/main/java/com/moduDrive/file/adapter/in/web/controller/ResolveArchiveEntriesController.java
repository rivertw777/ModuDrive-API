package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.ArchiveEntryResponse;
import com.moduDrive.file.adapter.in.web.dto.ResolveArchiveEntriesRequest;
import com.moduDrive.file.application.port.in.command.ResolveArchiveEntriesCommand;
import com.moduDrive.file.application.port.in.usecase.ResolveArchiveEntriesUseCase;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 선택 목록이 길 수 있어 POST를 쓴다 */
@WebAdapter
@RestController
@RequiredArgsConstructor
class ResolveArchiveEntriesController {

    private final ResolveArchiveEntriesUseCase resolveArchiveEntriesUseCase;

    @PostMapping("/internal/files/archive")
    public ApiResponse<List<ArchiveEntryResponse>> resolveArchiveEntries(
            @Valid @RequestBody ResolveArchiveEntriesRequest request) {
        List<ArchiveEntryResponse> entries = resolveArchiveEntriesUseCase
                .resolveArchiveEntries(new ResolveArchiveEntriesCommand(
                        request.fileIds().stream().map(FileId::new).toList(), new CallerId(request.userId())))
                .stream()
                .map(ArchiveEntryResponse::from)
                .toList();
        return ApiResponse.success(entries);
    }
}
