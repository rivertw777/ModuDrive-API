package com.moduDrive.file.adapter.in.web.dto;

import com.moduDrive.file.domain.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ShareFileRequest(
        @NotBlank @Email String email,
        @NotNull Role role,

        @Size(max = 1000) String message
) {}
