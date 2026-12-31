package com.moduDrive.file.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.FileShare.FileShareRole;
import com.moduDrive.file.domain.model.FileVersion.FileVersionHashes;
import com.moduDrive.file.domain.model.FileVersion.FileVersionUploadId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestValueObjectsTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    @DisplayName("빈 검색어는 거절한다")
    void rejectsABlankQuery(String query) {
        assertThatThrownBy(() -> new SearchQuery(query)).isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    @DisplayName("최근 문서 개수가 1~100을 벗어나면 거절한다")
    void rejectsAnOutOfRangeRecentLimit(int limit) {
        assertThatThrownBy(() -> new RecentFileLimit(limit)).isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @CsvSource({"0,100", "-1,100", "50,50", "200,200", "201,200"})
    @DisplayName("페이지 크기는 거절하지 않고 범위 안으로 맞춘다")
    void clampsThePageLimit(int requested, int applied) {
        assertThat(new PageLimit(requested).value()).isEqualTo(applied);
    }

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new CallerId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new MemberId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new PublicFileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new PublicFileId(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FilePath(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileShareId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileShareGranteeEmail(" ")).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileShareRole(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileVersionUploadId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new FileVersionHashes(null)).isInstanceOf(InvalidValueException.class);
    }
}
