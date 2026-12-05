package com.moduDrive.common.api.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** In the body, not the URL, to keep the id out of access logs. */
public record ValidateSessionRequest(
        @NotBlank String sessionId,
        boolean touch
) {
    @Override
    public String toString() {
        return "ValidateSessionRequest[sessionId=***, touch=" + touch + "]";
    }
}
