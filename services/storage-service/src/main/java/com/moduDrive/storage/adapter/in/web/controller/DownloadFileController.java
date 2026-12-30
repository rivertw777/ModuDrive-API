package com.moduDrive.storage.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;
import com.moduDrive.storage.application.port.in.command.DownloadFileCommand;
import com.moduDrive.storage.application.port.in.usecase.DownloadFileUseCase;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class DownloadFileController {

    private final DownloadFileUseCase downloadFileUseCase;

    /** 미디어 요소가 탐색할 수 있도록 {@code Range}를 지원한다 */
    @GetMapping("/api/v1/storage/view/{fileId}")
    public ResponseEntity<byte[]> viewFile(
            @RequestHeader("X_USER_ID") UUID callerId,
            @PathVariable UUID fileId,
            @RequestParam String fileName,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader) {
        DownloadFileCommand command = new DownloadFileCommand(
                new FileId(fileId), new CallerId(callerId));
        InlineResponses.RequestedRange range = InlineResponses.RequestedRange.parse(rangeHeader);
        return range == null
                ? InlineResponses.whole(downloadFileUseCase.download(command), fileName)
                : InlineResponses.partial(downloadFileUseCase.viewRange(command, range.start(), range.end()), fileName);
    }
}
