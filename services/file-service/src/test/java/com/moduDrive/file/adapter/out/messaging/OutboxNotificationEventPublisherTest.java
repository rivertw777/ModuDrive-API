package com.moduDrive.file.adapter.out.messaging;

import com.moduDrive.common.event.file.FileQueues;
import com.moduDrive.common.event.file.FileSharedNotified;
import com.moduDrive.common.infrastructure.messaging.outbox.OutboxEventRecorder;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class OutboxNotificationEventPublisherTest {

    @Mock
    private OutboxEventRecorder outboxEventRecorder;
    @InjectMocks
    private OutboxNotificationEventPublisher publisher;

    @Captor
    private ArgumentCaptor<Object> payloadCaptor;

    @Nested
    @DisplayName("파일 공유 인앱 알림 이벤트를 발행할 때")
    class WhenPublishingFileShared {

        @Test
        void sendsPayloadToFileSharedQueue() {
            UUID fileId = UUID.randomUUID();
            UUID recipientId = UUID.randomUUID();

            publisher.publishFileShared(new FileId(fileId), new FileShareGranteeId(recipientId), "report.pdf", "EDITOR", true, "홍길동", "owner@modudrive.com");

            then(outboxEventRecorder).should().record(
                    eq(FileQueues.FILE_SHARED), payloadCaptor.capture());
            assertThat(payloadCaptor.getValue())
                    .isInstanceOf(FileSharedNotified.class)
                    .satisfies(payload -> {
                        FileSharedNotified event = (FileSharedNotified) payload;
                        assertThat(event.eventId()).isNotNull();
                        assertThat(event.fileId()).isEqualTo(fileId);
                        assertThat(event.recipientId()).isEqualTo(recipientId);
                        assertThat(event.fileName()).isEqualTo("report.pdf");
                        assertThat(event.role()).isEqualTo("EDITOR");
                        assertThat(event.directory()).isTrue();
                        assertThat(event.sharerName()).isEqualTo("홍길동");
                        assertThat(event.sharerEmail()).isEqualTo("owner@modudrive.com");
                    });
        }

        @Test
        @DisplayName("발행할 때마다 새로운 eventId(멱등 키)를 생성한다")
        void generatesAFreshEventIdPerPublish() {
            UUID fileId = UUID.randomUUID();
            UUID recipientId = UUID.randomUUID();

            publisher.publishFileShared(new FileId(fileId), new FileShareGranteeId(recipientId), "report.pdf", "EDITOR", true, "홍길동", "owner@modudrive.com");
            publisher.publishFileShared(new FileId(fileId), new FileShareGranteeId(recipientId), "report.pdf", "EDITOR", true, "홍길동", "owner@modudrive.com");

            then(outboxEventRecorder).should(org.mockito.Mockito.times(2)).record(
                    eq(FileQueues.FILE_SHARED), payloadCaptor.capture());
            assertThat(payloadCaptor.getAllValues())
                    .extracting(payload -> ((FileSharedNotified) payload).eventId())
                    .doesNotHaveDuplicates();
        }
    }
}
