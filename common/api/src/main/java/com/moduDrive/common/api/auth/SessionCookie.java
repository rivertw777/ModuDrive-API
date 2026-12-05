package com.moduDrive.common.api.auth;

import java.util.Set;

/** Auth cookie names shared by auth-service (sets them) and the gateway (reads them, and keeps them
 * away from every other service). */
public final class SessionCookie {

    // The __Host- prefix forces Secure, Path=/ and host-only, so a sibling subdomain can't plant it.
    public static final String NAME = "__Host-session";

    public static final String DEVICE_NAME = "__Host-device";

    public static final String LOGIN_CHALLENGE_NAME = "__Host-login-challenge";

    /** Only auth-service reads these; the gateway strips them from requests to anything else. */
    public static final Set<String> AUTH_ONLY_NAMES = Set.of(NAME, DEVICE_NAME, LOGIN_CHALLENGE_NAME);

    private SessionCookie() {
    }
}
