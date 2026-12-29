package com.moduDrive.common.api.auth;

import java.util.Set;

public final class SessionCookie {

    // `__Host-` 접두사는 Secure, Path=/, 호스트 한정을 강제해 서브도메인이 쿠키를 심지 못한다
    public static final String NAME = "__Host-session";

    public static final String DEVICE_NAME = "__Host-device";

    public static final String LOGIN_CHALLENGE_NAME = "__Host-login-challenge";

    /** auth-service만 읽으며 gateway가 다른 서비스로 가는 요청에서 제거한다 */
    public static final Set<String> AUTH_ONLY_NAMES = Set.of(NAME, DEVICE_NAME, LOGIN_CHALLENGE_NAME);

    private SessionCookie() {
    }
}
