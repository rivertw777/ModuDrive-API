package com.moduDrive.mail.application.port.out;

import java.util.Map;

public interface SendMailPort {
    /**
     * {@code htmlBody}의 사용자 입력은 호출자가 이스케이프해야 하며,
     * 웹메일이 인라인 SVG를 지우므로 이미지는 PNG로 넣는다
     */
    void sendHtml(String deliveryId, String to, String subject, String htmlBody, String fromDisplayName, Map<String, byte[]> inlinePngImages);
}
