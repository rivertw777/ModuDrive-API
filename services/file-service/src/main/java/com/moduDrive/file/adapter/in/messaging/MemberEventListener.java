package com.moduDrive.file.adapter.in.messaging;

import com.moduDrive.common.core.annotation.EventListener;
import com.moduDrive.common.event.member.MemberQueues;
import com.moduDrive.common.event.member.MemberSignedUp;
import com.moduDrive.common.infrastructure.messaging.idempotency.ProcessedEvents;
import com.moduDrive.file.application.port.in.command.ClaimPendingFileSharesCommand;
import com.moduDrive.file.application.port.in.command.CreateNamespaceCommand;
import com.moduDrive.file.application.port.in.usecase.ClaimPendingFileSharesUseCase;
import com.moduDrive.file.application.port.in.usecase.CreateNamespaceUseCase;
import com.moduDrive.common.infrastructure.sqs.SqsAttributes;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.vo.MemberId;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.transaction.annotation.Transactional;

@EventListener
@RequiredArgsConstructor
class MemberEventListener {

    private final CreateNamespaceUseCase createNamespaceUseCase;
    private final ClaimPendingFileSharesUseCase claimPendingFileSharesUseCase;
    private final ProcessedEvents processedEvents;

    /** 초대 연결이 실패해도 회원의 드라이브는 남도록 namespace는 별도 트랜잭션으로 커밋한다 */
    @Transactional
    @SqsListener(MemberQueues.SIGNED_UP)
    void onMemberSignedUp(MemberSignedUp event,
                          @Header(SqsAttributes.DEDUPLICATION_ID) String deduplicationId) {
        if (!processedEvents.claim(MemberQueues.SIGNED_UP, deduplicationId)) {
            return;
        }
        createNamespaceUseCase.createNamespace(new CreateNamespaceCommand(new MemberId(event.memberId())));
        claimPendingFileSharesUseCase.claimPendingFileShares(
                new ClaimPendingFileSharesCommand(
                        new MemberId(event.memberId()), new FileShareGranteeEmail(event.email())));
        processedEvents.markProcessed(MemberQueues.SIGNED_UP, deduplicationId);
    }
}
