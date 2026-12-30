package com.moduDrive.mail.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredValueObjectsTest {

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new Email(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new DeliveryId(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new VerificationCode(" ")).isInstanceOf(InvalidValueException.class);
    }

    @Test
    @DisplayName("인증 코드는 문자열로 바꿔도 드러나지 않는다")
    void masksTheVerificationCode() {
        assertThat(new VerificationCode("042917").toString()).doesNotContain("042917");
    }
}
