package com.moduDrive.common.infrastructure.sqs;

public final class SqsAttributes {

    /** SQS 메시지 id는 보낼 때마다 바뀌므로 아웃박스 행 id로 만든 값을 쓴다 */
    public static final String DEDUPLICATION_ID = "DeduplicationId";

    private SqsAttributes() {
    }
}
