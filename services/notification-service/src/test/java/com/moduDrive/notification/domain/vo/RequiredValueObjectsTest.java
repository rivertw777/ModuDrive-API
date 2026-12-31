package com.moduDrive.notification.domain.vo;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileName;
import com.moduDrive.notification.domain.model.Notification.NotificationId;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;
import com.moduDrive.notification.domain.model.Notification.NotificationRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredValueObjectsTest {

    @Test
    @DisplayName("필수 값이 없으면 거절한다")
    void rejectsMissingRequiredValues() {
        assertThatThrownBy(() -> new CallerId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationEventId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationFileId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationFileName(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationRecipientId(null)).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> new NotificationRole(null)).isInstanceOf(InvalidValueException.class);
    }
}
