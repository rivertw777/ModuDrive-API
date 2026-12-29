package com.moduDrive.auth.adapter.in.web.controller;

import com.moduDrive.auth.application.port.in.usecase.SendLoginCodeUseCase;
import com.moduDrive.auth.exception.AuthExceptionCase;
import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@WebAdapter
@RestController
class SendLoginCodeController {

    private final SendLoginCodeUseCase sendLoginCodeUseCase;
    private final SessionCookieFactory sessionCookieFactory;

    @PostMapping("/api/v1/auth/verify-email/request")
    public ApiResponse<Void> sendLoginCode(HttpServletRequest httpServletRequest,
                                           HttpServletResponse httpServletResponse) {
        val challengeId = sessionCookieFactory.readLoginChallengeId(httpServletRequest)
                .orElseThrow(() -> new BusinessException(AuthExceptionCase.LOGIN_VERIFICATION_EXPIRED));
        sendLoginCodeUseCase.sendLoginCode(challengeId);
        // 코드를 다시 보내면 challenge TTL이 새로 시작되므로 쿠키 수명도 맞춘다
        sessionCookieFactory.setLoginChallengeId(httpServletResponse, challengeId);
        return ApiResponse.success();
    }

}
