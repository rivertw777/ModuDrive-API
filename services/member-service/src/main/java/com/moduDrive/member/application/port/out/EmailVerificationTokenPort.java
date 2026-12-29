package com.moduDrive.member.application.port.out;

public interface EmailVerificationTokenPort {

    CodeRequest requestCode(String email);

    void saveCode(String email, String code);

    /** 코드를 다시 쓸 수 없도록 확인과 무효화를 한 번에 한다 */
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
