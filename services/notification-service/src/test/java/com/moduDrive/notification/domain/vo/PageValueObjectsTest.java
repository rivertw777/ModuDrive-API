package com.moduDrive.notification.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageValueObjectsTest {

    @Test
    @DisplayName("음수 페이지는 거절한다")
    void rejectsANegativePage() {
        assertThatThrownBy(() -> new PageNumber(-1)).isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    @DisplayName("페이지 크기가 1~100을 벗어나면 거절한다")
    void rejectsAnOutOfRangeSize(int size) {
        assertThatThrownBy(() -> new PageSize(size)).isInstanceOf(InvalidValueException.class);
    }
}
