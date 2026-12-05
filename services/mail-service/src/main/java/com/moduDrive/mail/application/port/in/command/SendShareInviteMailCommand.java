package com.moduDrive.mail.application.port.in.command;

import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.UUID;

@Getter
@EqualsAndHashCode
public class SendShareInviteMailCommand {

    private final String email;
    private final String fileName;
    private final boolean directory;

    private final String category;
    private final UUID fileId;
    private final String granterName;
    private final String granterEmail;

    private final String message;
    /** Set only for guest invites. It opens the file without logging in. */
    private final UUID inviteToken;

    private final String deliveryId;

    public SendShareInviteMailCommand(
            String email, String fileName, boolean directory, String category, UUID fileId,
            String granterName, String granterEmail, String message, UUID inviteToken,
            String deliveryId) {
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
    }
}
