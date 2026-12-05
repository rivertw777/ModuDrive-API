package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.MemberEmail;

public interface KnownDevicePort {

    boolean isKnown(MemberEmail memberEmail, DeviceId deviceId);

    boolean refreshIfKnown(String memberId, MemberEmail memberEmail, DeviceId deviceId);

    DeviceId remember(String memberId, MemberEmail memberEmail, DeviceId deviceId);
}
