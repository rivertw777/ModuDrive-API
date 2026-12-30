package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.PublicFileResponse;
import com.moduDrive.file.application.port.in.command.ListPublicDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.ListPublicDirectoryUseCase;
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
class ListPublicDirectoryController {

    private final ListPublicDirectoryUseCase listPublicDirectoryUseCase;

    @GetMapping("/api/v1/files/public/{fileId}/children")
    public ApiResponse<List<PublicFileResponse>> listChildren(@PathVariable String fileId,
                                                                @RequestParam(required = false) String key) {
        List<PublicFileResponse> children = listPublicDirectoryUseCase
                .listPublicDirectory(new ListPublicDirectoryCommand(new PublicFileId(fileId), key))
                .stream()
                .map(PublicFileResponse::from)
                .toList();
        return ApiResponse.success(children);
    }
}
