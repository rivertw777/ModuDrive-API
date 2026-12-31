package com.moduDrive.storage.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.storage.adapter.in.web.dto.ArchiveTokenResponse;
import com.moduDrive.storage.adapter.in.web.dto.PrepareArchiveRequest;
import com.moduDrive.storage.application.port.in.command.PrepareArchiveCommand;
import com.moduDrive.storage.application.port.in.usecase.PrepareArchiveUseCase;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** 오류는 준비 단계에서 JSON으로 답하고, 다운로드는 브라우저가 직접 하도록 토큰 링크로 나눈다 */
@WebAdapter
@RestController
@RequiredArgsConstructor
class PrepareArchiveController {

    private final PrepareArchiveUseCase prepareArchiveUseCase;

    @PostMapping("/api/v1/storage/archive")
    public ApiResponse<ArchiveTokenResponse> prepareArchive(
            @RequestHeader("X_USER_ID") UUID callerId,
            @Valid @RequestBody PrepareArchiveRequest request) {
        String token = prepareArchiveUseCase.prepare(new PrepareArchiveCommand(
                new CallerId(callerId), null, request.fileIds().stream().map(FileId::new).toList()));
        return ApiResponse.success(new ArchiveTokenResponse(token));
    }

    @PostMapping("/api/v1/storage/public/archive")
    public ApiResponse<ArchiveTokenResponse> preparePublicArchive(
            @RequestParam(required = false) String key,
            @Valid @RequestBody PrepareArchiveRequest request) {
        String token = prepareArchiveUseCase.prepare(new PrepareArchiveCommand(
                null, key, request.fileIds().stream().map(FileId::new).toList()));
        return ApiResponse.success(new ArchiveTokenResponse(token));
    }
}
