package com.moduDrive.common.api.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** 세션 id가 접근 로그에 남지 않도록 URL이 아닌 본문에 담는다 */
public record ValidateSessionRequest(
        @NotBlank String sessionId,
        boolean touch
) {
    @Override
    public String toString() {
        return "ValidateSessionRequest[sessionId=***, touch=" + touch + "]";
    }
}
