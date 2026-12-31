package com.moduDrive.storage.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredValueObjectsTest {

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new CallerId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new BlockOwnerId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new PublicFileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new PublicFileId(" ")).isInstanceOf(InvalidValueException.class);
    }
}
