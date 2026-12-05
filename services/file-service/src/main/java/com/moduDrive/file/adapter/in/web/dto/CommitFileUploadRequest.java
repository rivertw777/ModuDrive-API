package com.moduDrive.file.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** {@code directories} are folders no file creates (e.g. empty ones). Either list may be omitted, not both. */
public record CommitFileUploadRequest(
        @Size(max = 100) List<@NotNull @Valid File> files,
        @Size(max = 1000) List<@NotNull @Valid Directory> directories
) {
    public CommitFileUploadRequest {
        files = files == null ? List.of() : files;
        directories = directories == null ? List.of() : directories;
    }

    @AssertTrue(message = "올릴 파일이나 폴더가 없습니다.")
    public boolean isNotEmpty() {
        return !files.isEmpty() || !directories.isEmpty();
    }

    public record Directory(

            @NotBlank @Size(max = 255) String path,
            @NotBlank @Size(max = 255) String name
    ) {}

    public record File(

            @NotBlank @Size(max = 255) String path,
            @NotBlank @Size(max = 255) String name,
            @NotNull UUID uploadId,

            @NotNull @PositiveOrZero Long size,
            // 5GB / 4MB
            @NotNull @Size(max = 1280) List<@NotNull @Pattern(regexp = "[0-9a-f]{64}") String> blocklist
    ) {}
}
