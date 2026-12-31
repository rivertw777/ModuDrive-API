package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.PublicFileResponse;
import com.moduDrive.file.application.port.in.command.GetPublicFileCommand;
import com.moduDrive.file.application.port.in.usecase.GetPublicFileUseCase;
import com.moduDrive.file.domain.vo.PublicFileId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 잘못된 형식도 틀린 값과 같이 404가 되도록 String으로 받는다 */
@WebAdapter
@RestController
@RequiredArgsConstructor
class GetPublicFileController {

    private final GetPublicFileUseCase getPublicFileUseCase;

    @GetMapping("/api/v1/files/public/{fileId}")
    public ApiResponse<PublicFileResponse> getPublicFile(@PathVariable String fileId,
                                                         @RequestParam(required = false) String key) {
        var file = getPublicFileUseCase.getPublicFile(new GetPublicFileCommand(
                new PublicFileId(fileId), key));
        return ApiResponse.success(PublicFileResponse.from(file));
    }
}
