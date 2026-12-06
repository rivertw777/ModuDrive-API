package com.moduDrive.auth.domain.model;

import com.moduDrive.auth.domain.vo.MemberEmail;

public record LoginChallenge(MemberAuthData memberAuthData, MemberEmail memberEmail) {
}
