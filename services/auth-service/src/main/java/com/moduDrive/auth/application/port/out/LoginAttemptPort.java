package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.MemberEmail;

/** 알려진 기기는 따로 세어 다른 곳의 실패로 잠기지 않게 한다 */
public interface LoginAttemptPort {

    boolean tryAttempt(MemberEmail memberEmail, DeviceId knownDevice);

    void clearAttempts(MemberEmail memberEmail, DeviceId knownDevice);
}
