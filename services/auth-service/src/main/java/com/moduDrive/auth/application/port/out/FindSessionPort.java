package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.model.MemberAuthData;
import com.moduDrive.auth.domain.vo.SessionId;

import java.util.Optional;

public interface FindSessionPort {
    /** With {@code touch}, also restarts the idle timeout. */
    Optional<MemberAuthData> findSession(SessionId sessionId, boolean touch);
}
