package com.moduDrive.member.application.port.out;

public interface EmailVerificationTokenPort {

    CodeRequest requestCode(String email);

    void saveCode(String email, String code);

    /** Matches and invalidates in one step so the code can't be replayed. */
    CodeConfirmation confirmCode(String email, String code);

    void markVerified(String email);

    boolean consumeVerified(String email);

    enum CodeRequest {
        ALLOWED,

        TOO_SOON,

        TOO_MANY
    }

    enum CodeConfirmation {
        MATCHED,

        MISMATCHED,

        EXPIRED,

        EXHAUSTED
    }
}
