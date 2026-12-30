package com.moduDrive.member.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import com.moduDrive.member.domain.model.Member.MemberId;
import com.moduDrive.member.domain.model.Member.MemberName;
import com.moduDrive.member.domain.model.Member.MemberPassword;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredValueObjectsTest {

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new MemberId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberName(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberEmail(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberPassword(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new VerificationCode(null)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    @DisplayName("비밀번호와 인증 코드는 로그에 남지 않는다")
    void masksSecrets() {
        assertThat(new MemberPassword("raw-password").toString()).doesNotContain("raw-password");
        assertThat(new VerificationCode("123456").toString()).doesNotContain("123456");
    }
}
