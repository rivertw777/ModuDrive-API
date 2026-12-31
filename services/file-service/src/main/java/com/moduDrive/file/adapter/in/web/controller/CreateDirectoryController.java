package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.CreateDirectoryRequest;
import com.moduDrive.file.adapter.in.web.dto.FileResponse;
import com.moduDrive.file.application.port.in.command.CreateDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.CreateDirectoryUseCase;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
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
class CreateDirectoryController {

    private final CreateDirectoryUseCase createDirectoryUseCase;

    @PostMapping("/api/v1/directories")
    public ApiResponse<FileResponse> createDirectory(
            @RequestHeader("X_USER_ID") UUID callerId,
            @Valid @RequestBody CreateDirectoryRequest request) {
        var directory = createDirectoryUseCase.createDirectory(
                new CreateDirectoryCommand(
                        new CallerId(callerId), new FileName(request.name()), new FilePath(request.path()))
        );
        return ApiResponse.success(FileResponse.from(directory));
    }
}
