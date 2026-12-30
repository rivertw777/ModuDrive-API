package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FilePageResponse;
import com.moduDrive.file.application.port.in.command.ListSharedWithMeCommand;
import com.moduDrive.file.application.port.in.usecase.ListSharedWithMeUseCase;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class ListSharedWithMeController {

    private final ListSharedWithMeUseCase listSharedWithMeUseCase;

    @GetMapping("/api/v1/files/shared-with-me")
    public ApiResponse<FilePageResponse> listSharedWithMe(
            @RequestHeader("X_USER_ID") UUID callerId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int size) {
        var command = new ListSharedWithMeCommand(new CallerId(callerId), cursor, new PageLimit(size));
        return ApiResponse.success(FilePageResponse.from(listSharedWithMeUseCase.listSharedWithMe(command)));
    }
}
