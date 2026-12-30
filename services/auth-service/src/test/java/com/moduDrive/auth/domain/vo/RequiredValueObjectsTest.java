package com.moduDrive.auth.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredValueObjectsTest {

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new SessionId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new DeviceId(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new LoginChallengeId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberEmail(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberPassword(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new VerificationCode(" ")).isInstanceOf(InvalidValueException.class);
    }

    @Test
    @DisplayName("비밀번호와 인증 코드는 로그에 남지 않는다")
    void masksSecrets() {
        assertThat(new MemberPassword("raw-password").toString()).doesNotContain("raw-password");
        assertThat(new VerificationCode("123456").toString()).doesNotContain("123456");
    }
}
