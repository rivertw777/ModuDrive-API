package com.moduDrive.mail.application.service;

import com.moduDrive.mail.application.port.in.command.SendVerificationMailCommand;
import com.moduDrive.mail.application.port.in.command.SendVerificationMailCommand.Purpose;
import com.moduDrive.mail.application.port.out.SendMailPort;
import com.moduDrive.mail.domain.vo.DeliveryId;
import com.moduDrive.mail.domain.vo.Email;
import com.moduDrive.mail.domain.vo.VerificationCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class SendVerificationMailServiceTest {

    @Mock
    private SendMailPort sendMailPort;
    @InjectMocks
    private SendVerificationMailService sendVerificationMailService;

    @Nested
    @DisplayName("인증 메일 발송을 요청받았을 때")
    class WhenRequested {

        @Test
        void sendsMailContainingVerificationCode() {
            SendVerificationMailCommand command =
                    new SendVerificationMailCommand(
                            new Email("river@modudrive.com"), new VerificationCode("042917"), Purpose.SIGN_UP,
                            new DeliveryId("d1"));

            sendVerificationMailService.sendVerificationMail(command);

            then(sendMailPort).should().sendHtml(eq("d1"),
                    eq("river@modudrive.com"),
                    contains("인증"),
                    argThat(html -> html.contains("042917") && html.contains("cid:logo") && !html.contains("{{")),
                    eq("ModuDrive"),
                    argThat(images -> images.containsKey("logo") && images.containsKey("warning")));
        }
    }

    @Nested
    @DisplayName("새 기기 로그인 인증 메일 발송을 요청받았을 때")
    class WhenRequestedForLogin {

        @Test
        void sendsLoginWordedMailContainingVerificationCode() {
            sendVerificationMailService.sendVerificationMail(
                    new SendVerificationMailCommand(
                            new Email("river@modudrive.com"), new VerificationCode("042917"), Purpose.LOGIN,
                            new DeliveryId("d1")));

            then(sendMailPort).should().sendHtml(eq("d1"),
                    eq("river@modudrive.com"),
                    contains("로그인"),
                    argThat(html -> html.contains("042917") && html.contains("로그인") && !html.contains("회원가입")
                            && !html.contains("{{")),
                    eq("ModuDrive"),
                    argThat(images -> images.containsKey("logo") && images.containsKey("warning")));
        }
    }
}
