package com.moduDrive.mail.application.port.out;

/** 재시도해도 같은 이유로 실패한다 */
public class MailRejectedException extends RuntimeException {

    /** 제공자의 메시지에는 수신자 주소가 있을 수 있어 담지 않는다 */
    public MailRejectedException(String reason) {
        super(reason);
    }
}
