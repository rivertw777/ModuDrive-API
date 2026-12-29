package com.moduDrive.storage.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record FindUploadedBlocksRequest(
        @NotNull UUID ownerId,
        // 5GB 파일을 4MB 블록으로 나눈 개수다
        @NotNull @Size(max = 1280) List<@NotNull @Pattern(regexp = "[0-9a-f]{64}") String> hashes
) {}
