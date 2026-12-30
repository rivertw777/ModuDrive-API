package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FileResponse;
import com.moduDrive.file.application.port.in.command.GetFileCommand;
import com.moduDrive.file.application.port.in.command.RecordFileAccessCommand;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.GetFileUseCase;
import com.moduDrive.file.application.port.in.usecase.RecordFileAccessUseCase;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class GetFileController {

    private final GetFileUseCase getFileUseCase;
    private final RecordFileAccessUseCase recordFileAccessUseCase;

    @GetMapping("/api/v1/files/{fileId}")
    public ApiResponse<FileResponse> getFile(
            @RequestHeader("X_USER_ID") UUID callerId,
            @PathVariable UUID fileId) {
        FileView view = getFileUseCase.getFile(new GetFileCommand(new FileId(fileId), new CallerId(callerId)));
        // 폴더는 최근 문서함에 넣지 않으며 recordAccess는 예외를 던지지 않는다
        if (!view.file().isDirectory()) {
            recordFileAccessUseCase.recordAccess(new RecordFileAccessCommand(
                    new CallerId(callerId), new FileId(fileId)));
        }
        return ApiResponse.success(FileResponse.from(view));
    }
}
