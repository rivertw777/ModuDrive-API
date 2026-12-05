package com.moduDrive.mail.application.port.out;

import java.util.Map;

public interface SendMailPort {
    /** {@code htmlBody} is trusted HTML: callers must escape user text. Images are PNG because webmail
     * strips inline SVG. */
    void sendHtml(String deliveryId, String to, String subject, String htmlBody, String fromDisplayName, Map<String, byte[]> inlinePngImages);
}
