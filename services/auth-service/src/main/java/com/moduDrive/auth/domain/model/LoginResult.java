package com.moduDrive.auth.domain.model;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.LoginChallengeId;
import com.moduDrive.auth.domain.vo.SessionId;

public sealed interface LoginResult {

    record SignedIn(SessionId sessionId, DeviceId deviceId) implements LoginResult {
    }

    record VerificationRequired(LoginChallengeId challengeId) implements LoginResult {
    }
}
