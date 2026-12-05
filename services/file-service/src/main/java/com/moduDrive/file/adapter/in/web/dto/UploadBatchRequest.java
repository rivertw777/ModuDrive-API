package com.moduDrive.file.adapter.in.web.dto;

import com.moduDrive.file.application.port.in.command.UploadBatchCommand.ConflictResolution;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public record UploadBatchRequest(

        @NotBlank String path,
        @NotEmpty @Size(max = 5000, message = "한 번에 5,000개까지 올릴 수 있습니다.")
        List<@NotNull @Valid Item> items,

        Map<String, @NotNull ConflictResolution> resolutions
) {
    public record Item(
            /** The cap also bounds nesting depth, so parsing can't go quadratic. */
            @NotBlank @Size(max = 255) String relativePath,
            @NotNull Boolean directory,

            @PositiveOrZero Long size
    ) {}
}
