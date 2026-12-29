package com.moduDrive.common.infrastructure.sqs;

import com.moduDrive.common.infrastructure.messaging.PermanentFailures;
import software.amazon.awssdk.awscore.exception.AwsServiceException;

final class SqsFailures {

    private SqsFailures() {
    }

    /** 장애, 5xx, 스로틀링, 권한 거부는 모든 메시지가 함께 실패하고 나중에 풀리므로 영구 실패가 아니다 */
    static boolean isPermanentSendFailure(Throwable failure) {
        return PermanentFailures.isPermanentForPublisher(failure)
                || PermanentFailures.findCause(failure, cause -> cause instanceof AwsServiceException aws
                && aws.statusCode() == 400 && !aws.isThrottlingException()) != null;
    }

    static boolean isPermanentBatchEntryFailure(Object senderFault, Object code) {
        return Boolean.TRUE.equals(senderFault)
                && !(code instanceof String c && c.toLowerCase().contains("throttl"));
    }
}
