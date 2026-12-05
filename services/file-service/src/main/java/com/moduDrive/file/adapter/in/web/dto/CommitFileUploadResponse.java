package com.moduDrive.file.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase.CommitResult;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

public record CommitFileUploadResponse(List<Result> results, List<DirectoryResult> directories) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DirectoryResult(UUID fileId, Error error) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Result(List<String> needBlocks, UUID fileId, UUID versionId, Error error) {}

    /** {@code retryAfter} stands in for the header, since the response itself is a 200. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Error(int status, String message, Integer retryAfter) {}

    public static CommitFileUploadResponse from(List<CommitResult> results,
                                                List<CommitFileUploadUseCase.DirectoryResult> directories) {
        return new CommitFileUploadResponse(
                results.stream().map(r -> new Result(
                        r.needBlocks(),
                        r.version() == null ? null : r.version().getFileId(),
                        r.version() == null ? null : r.version().getId(),
                        error(r.error())
                )).toList(),
                directories.stream().map(r -> new DirectoryResult(r.fileId(), error(r.error()))).toList());
    }

    private static Error error(ExceptionCase error) {
        if (error == null) {
            return null;
        }
        Integer retryAfter = error.getHttpStatus() == HttpStatus.SERVICE_UNAVAILABLE
                ? Integer.valueOf(GlobalExceptionHandler.RETRY_AFTER_SECONDS) : null;
        return new Error(error.getHttpStatus().value(), error.getMessage(), retryAfter);
    }
}
