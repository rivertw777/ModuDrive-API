package com.moduDrive.auth.adapter.in.web.controller;

import com.moduDrive.auth.adapter.in.web.dto.SessionResponse;
import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** gateway가 이미 세션을 검증해 여기서는 다시 확인하지 않는다 */
@WebAdapter
@RestController
class GetSessionController {

    @GetMapping("/api/v1/auth/session")
    public ApiResponse<SessionResponse> getSession(@RequestHeader("X_USER_ID") String callerId) {
        return ApiResponse.success(new SessionResponse(callerId));
    }

}
