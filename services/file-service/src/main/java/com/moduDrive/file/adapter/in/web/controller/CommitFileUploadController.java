package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.CommitFileUploadRequest;
import com.moduDrive.file.adapter.in.web.dto.CommitFileUploadResponse;
import com.moduDrive.file.application.port.in.command.CommitDirectoryCommand;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileVersion.FileVersionHashes;
import com.moduDrive.file.domain.model.FileVersion.FileVersionUploadId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.UploadName;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class CommitFileUploadController {

    private final CommitFileUploadUseCase commitFileUploadUseCase;

    @PostMapping("/api/v1/files/commit")
    public ApiResponse<CommitFileUploadResponse> commit(
            @RequestHeader("X_USER_ID") UUID callerId,
            @Valid @RequestBody CommitFileUploadRequest request) {
        return ApiResponse.success(CommitFileUploadResponse.from(
                commitFileUploadUseCase.commit(request.files().stream()
                        .map(file -> new CommitFileUploadCommand(
                                new CallerId(callerId), new FilePath(file.path()), new UploadName(file.name()),
                                new FileVersionUploadId(file.uploadId()), file.size(),
                                new FileVersionHashes(file.blocklist())))
                        .toList()),
                commitFileUploadUseCase.commitDirectories(request.directories().stream()
                        .map(directory -> new CommitDirectoryCommand(
                                new CallerId(callerId), new FilePath(directory.path()),
                                new UploadName(directory.name())))
                        .toList())));
    }
}
