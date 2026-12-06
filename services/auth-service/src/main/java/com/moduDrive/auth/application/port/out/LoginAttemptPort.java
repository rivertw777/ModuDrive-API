package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.MemberEmail;

/** A known device has its own count, so failures elsewhere can't lock the member out of it. */
public interface LoginAttemptPort {

    boolean tryAttempt(MemberEmail memberEmail, DeviceId knownDevice);

    void clearAttempts(MemberEmail memberEmail, DeviceId knownDevice);
}
