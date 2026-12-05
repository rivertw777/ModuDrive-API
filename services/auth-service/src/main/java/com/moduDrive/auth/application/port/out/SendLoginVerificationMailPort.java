package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.vo.MemberEmail;

public interface SendLoginVerificationMailPort {

    void sendLoginVerificationMail(MemberEmail memberEmail, String code);
}
