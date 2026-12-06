package com.moduDrive.common.event.member;

/** Queues member-service publishes to. */
public final class MemberQueues {

    public static final String SIGNED_UP = "member-signed-up";
    public static final String SIGN_UP_VERIFICATION_MAIL_REQUESTED = "mail-verification-requested";

    private MemberQueues() {
    }
}
