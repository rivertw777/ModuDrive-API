package com.moduDrive.mail.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.mail.domain.vo.DeliveryId;
import com.moduDrive.mail.domain.vo.Email;
import com.moduDrive.mail.domain.vo.FileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.UUID;


@Getter
@EqualsAndHashCode(callSuper = false)
public class SendShareInviteMailCommand extends SelfValidating<SendShareInviteMailCommand> {

    @NotNull
    private final Email email;

    @NotNull
    private final String fileName;

    private final boolean directory;

    /** null이거나 모르는 분류면 기본 아이콘을 쓴다 */
    private final String category;

    @NotNull
    private final FileId fileId;

    /** 공유한 사람을 조회하지 못하면 {@code granterEmail}과 함께 null이다 */
    private final String granterName;

    private final String granterEmail;

    /** 초대 메시지를 쓰지 않았으면 null이다 */
    private final String message;

    /** 회원에게 보내는 초대면 null이다 */
    private final UUID inviteToken;

    @NotNull
    private final DeliveryId deliveryId;

    public SendShareInviteMailCommand(Email email, String fileName, boolean directory, String category,
                                      FileId fileId, String granterName, String granterEmail, String message,
                                      UUID inviteToken, DeliveryId deliveryId) {
        this.email = email;
        this.fileName = fileName;
        this.directory = directory;
        this.category = category;
        this.fileId = fileId;
        this.granterName = granterName;
        this.granterEmail = granterEmail;
        this.message = message;
        this.inviteToken = inviteToken;
        this.deliveryId = deliveryId;
        this.validateSelf();
    }
}
