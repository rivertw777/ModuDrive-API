package com.moduDrive.storage.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.storage.application.port.in.usecase.OpenArchiveUseCase;
import com.moduDrive.storage.application.port.in.usecase.OpenArchiveUseCase.Archive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;

@WebAdapter
@RestController
@RequiredArgsConstructor
class OpenArchiveController {

    private final OpenArchiveUseCase openArchiveUseCase;

    /** 일회용 토큰이 인증을 대신하므로 공개한다 */
    @GetMapping("/api/v1/storage/public/archive/{token}")
    public ResponseEntity<StreamingResponseBody> downloadArchive(@PathVariable String token) {
        Archive archive = openArchiveUseCase.open(token);
        StreamingResponseBody body = archive.writer()::writeTo;
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(archive.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archive.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store");
        // 브라우저가 중간에 끊긴 다운로드를 알아챌 수 있게 한다
        if (archive.contentLength() != null) {
            response.contentLength(archive.contentLength());
        }
        return response.body(body);
    }
}
