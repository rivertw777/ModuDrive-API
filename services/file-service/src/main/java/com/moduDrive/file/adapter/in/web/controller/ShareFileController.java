package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FileShareResponse;
import com.moduDrive.file.adapter.in.web.dto.ShareFileRequest;
import com.moduDrive.file.application.port.in.command.ShareFileCommand;
import com.moduDrive.file.application.port.in.usecase.ShareFileUseCase;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.model.FileShare.FileShareRole;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class ShareFileController {

    private final ShareFileUseCase shareFileUseCase;

    @PostMapping("/api/v1/files/{fileId}/shares")
    public ApiResponse<FileShareResponse> shareFile(
            @RequestHeader("X_USER_ID") UUID callerId,
            @PathVariable UUID fileId,
            @Valid @RequestBody ShareFileRequest request) {
        var fileShare = shareFileUseCase.shareFile(
                new ShareFileCommand(
                        new FileId(fileId), new CallerId(callerId), new FileShareGranteeEmail(request.email()),
                        new FileShareRole(request.role()), request.message())
        );
        // 비회원 초대면 비어 있다
        return ApiResponse.success(fileShare.map(FileShareResponse::from).orElse(null));
    }
}
