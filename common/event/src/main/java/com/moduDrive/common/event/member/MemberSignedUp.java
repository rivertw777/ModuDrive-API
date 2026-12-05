package com.moduDrive.common.event.member;

import java.util.UUID;

public record MemberSignedUp(UUID memberId, String email) {
}
