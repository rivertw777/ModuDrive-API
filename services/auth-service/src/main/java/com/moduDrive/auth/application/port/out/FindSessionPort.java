package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.model.MemberAuthData;
import com.moduDrive.auth.domain.vo.SessionId;

import java.util.Optional;

public interface FindSessionPort {
    /** {@code touch}가 true면 유휴 만료 시간도 다시 시작한다 */
    Optional<MemberAuthData> findSession(SessionId sessionId, boolean touch);
}
