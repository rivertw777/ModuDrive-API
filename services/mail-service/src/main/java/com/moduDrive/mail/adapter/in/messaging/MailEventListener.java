package com.moduDrive.mail.adapter.in.messaging;

import com.moduDrive.common.core.annotation.EventListener;
import com.moduDrive.common.event.auth.AuthQueues;
import com.moduDrive.common.event.auth.LoginVerificationMailRequested;
import com.moduDrive.common.event.file.FileQueues;
import com.moduDrive.common.event.file.ShareInviteMailRequested;
import com.moduDrive.common.event.member.MemberQueues;
import com.moduDrive.common.event.member.SignUpVerificationMailRequested;
import com.moduDrive.common.infrastructure.messaging.PermanentConsumeException;
import com.moduDrive.common.infrastructure.messaging.RetryLaterException;
import com.moduDrive.common.infrastructure.messaging.idempotency.ProcessedEvents;
import com.moduDrive.common.infrastructure.sqs.SqsAttributes;
import com.moduDrive.mail.application.port.in.command.SendShareInviteMailCommand;
import com.moduDrive.mail.application.port.in.command.SendVerificationMailCommand;
import com.moduDrive.mail.application.port.in.command.SendVerificationMailCommand.Purpose;
import com.moduDrive.mail.application.port.in.usecase.SendShareInviteMailUseCase;
import com.moduDrive.mail.application.port.in.usecase.SendVerificationMailUseCase;
import com.moduDrive.mail.domain.vo.DeliveryId;
import com.moduDrive.mail.domain.vo.Email;
import com.moduDrive.mail.domain.vo.FileId;
import com.moduDrive.mail.domain.vo.VerificationCode;
import com.moduDrive.mail.exception.MailOutcomeUnknownException;
import com.moduDrive.mail.exception.MailRejectedException;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.Header;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.function.Consumer;

@EventListener
@RequiredArgsConstructor
class MailEventListener {

    private final SendVerificationMailUseCase sendVerificationMailUseCase;
    private final SendShareInviteMailUseCase sendShareInviteMailUseCase;
    /** SES가 만드는 메시지라 common:event에 두지 않는다 */
    static final String SES_EVENTS_QUEUE = "mail-ses-events";
    // SesMailAdapter.DELIVERY_TAG와 같아야 하며 어댑터끼리는 서로 참조하지 않는다
    private static final String DELIVERY_TAG = "deliveryId";
    /** 시간 초과된 전송은 이 시간 동안 SES Send 이벤트를 기다린 뒤 재시도한다 */
    static final Duration SEND_EVENT_WAIT = Duration.ofSeconds(60);

    private final ProcessedEvents processedEvents;
    private final JsonMapper jsonMapper;

    @SqsListener(MemberQueues.SIGN_UP_VERIFICATION_MAIL_REQUESTED)
    void onSignUpVerificationRequested(SignUpVerificationMailRequested event,
                                       @Header(SqsAttributes.DEDUPLICATION_ID) String deduplicationId) {
        sendOnce(MemberQueues.SIGN_UP_VERIFICATION_MAIL_REQUESTED, deduplicationId, deliveryId ->
                sendVerificationMailUseCase.sendVerificationMail(
                        new SendVerificationMailCommand(
                                new Email(event.email()), new VerificationCode(event.verificationCode()),
                                Purpose.SIGN_UP, new DeliveryId(deliveryId))));
    }

    @SqsListener(AuthQueues.LOGIN_VERIFICATION_MAIL_REQUESTED)
    void onLoginVerificationRequested(LoginVerificationMailRequested event,
                                      @Header(SqsAttributes.DEDUPLICATION_ID) String deduplicationId) {
        sendOnce(AuthQueues.LOGIN_VERIFICATION_MAIL_REQUESTED, deduplicationId, deliveryId ->
                sendVerificationMailUseCase.sendVerificationMail(
                        new SendVerificationMailCommand(
                                new Email(event.email()), new VerificationCode(event.verificationCode()),
                                Purpose.LOGIN, new DeliveryId(deliveryId))));
    }

    @SqsListener(FileQueues.SHARE_INVITE_MAIL_REQUESTED)
    void onShareInviteRequested(ShareInviteMailRequested event,
                                @Header(SqsAttributes.DEDUPLICATION_ID) String deduplicationId) {
        sendOnce(FileQueues.SHARE_INVITE_MAIL_REQUESTED, deduplicationId, deliveryId ->
                sendShareInviteMailUseCase.sendShareInviteMail(
                        new SendShareInviteMailCommand(
                                new Email(event.granteeEmail()), event.fileName(),
                                event.directory(), event.category(),
                                new FileId(event.fileId()), event.granterName(),
                                event.granterEmail(), event.message(),
                                event.inviteToken(), new DeliveryId(deliveryId))));
    }

    /** 시간 초과된 전송이 다시 전달돼도 건너뛰도록 처리 완료로 남긴다 */
    @SqsListener(SES_EVENTS_QUEUE)
    void onSesEvent(String body) {
        if (!body.startsWith("{")) {
            return;
        }
        JsonNode event = jsonMapper.readTree(body);
        String deliveryId = event.path("mail").path("tags").path(DELIVERY_TAG).path(0).asString(null);
        if (!"Send".equals(event.path("eventType").asString(null)) || deliveryId == null) {
            return;
        }
        int split = deliveryId.indexOf('_');
        if (split <= 0) {
            return;
        }
        processedEvents.markProcessed(deliveryId.substring(0, split), deliveryId.substring(split + 1));
    }

    // 시간 초과된 전송은 실제로 나갔을 수 있어 선점을 유지한 채 나중에 다시 확인한다
    private void sendOnce(String queue, String deduplicationId, Consumer<String> send) {
        if (!processedEvents.claim(queue, deduplicationId)) {
            return;
        }
        try {
            // SES 태그 값은 영문, 숫자, _, -만 허용한다
            send.accept(queue + "_" + deduplicationId);
        } catch (MailOutcomeUnknownException e) {
            throw new RetryLaterException(SEND_EVENT_WAIT, e);
        } catch (MailRejectedException e) {
            // 재시도해도 거절되므로 DLQ로 보내고, redrive 때 보낼 수 있게 선점은 푼다
            processedEvents.release(queue, deduplicationId);
            throw new PermanentConsumeException(e);
        } catch (RuntimeException e) {
            processedEvents.release(queue, deduplicationId);
            throw e;
        }
        processedEvents.markProcessed(queue, deduplicationId);
    }
}
