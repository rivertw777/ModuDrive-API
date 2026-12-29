package com.moduDrive.mail.adapter.out.mail;

import com.moduDrive.mail.application.port.out.MailRejectedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.util.Map;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.MimeMessageHelper;

final class HtmlMime {

    private HtmlMime() {
    }

    static MimeMessage build(MimeMessage message, String from, String to, String subject, String htmlBody,
            String fromDisplayName, Map<String, byte[]> inlinePngImages) {
        try {
            // addInline은 multipart=true여야 동작한다
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            if (fromDisplayName != null) {
                helper.setFrom(from, fromDisplayName);
            } else {
                helper.setFrom(from);
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            for (Map.Entry<String, byte[]> image : inlinePngImages.entrySet()) {
                helper.addInline(image.getKey(), new ByteArrayResource(image.getValue()), "image/png");
            }
            return message;
        } catch (MessagingException | UnsupportedEncodingException e) {
            // AddressException의 메시지에 주소가 들어 있어 타입만 남긴다
            throw new MailRejectedException(e.getClass().getName());
        }
    }
}
