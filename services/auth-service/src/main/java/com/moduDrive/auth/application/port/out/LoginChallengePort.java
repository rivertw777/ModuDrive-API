package com.moduDrive.auth.application.port.out;

import com.moduDrive.auth.domain.model.LoginChallenge;
import com.moduDrive.auth.domain.model.MemberAuthData;
import com.moduDrive.auth.domain.vo.LoginChallengeId;
import com.moduDrive.auth.domain.vo.MemberEmail;

public interface LoginChallengePort {

    LoginChallengeId createChallenge(MemberAuthData memberAuthData, MemberEmail memberEmail);

    MemberEmail findEmail(LoginChallengeId challengeId);

    CodeRequest requestCode(MemberEmail memberEmail);

    void issueCode(LoginChallengeId challengeId, String code);

    /** 틀린 횟수를 넘겨도 challenge는 남아 코드만 다시 받으면 된다 */
    LoginChallenge confirmChallenge(LoginChallengeId challengeId, String code);

    enum CodeRequest {
        ALLOWED,

        TOO_SOON,

        TOO_MANY
    }
}
