package com.moduDrive.file.application.port.in.command;

import com.moduDrive.file.domain.model.File;
import lombok.Getter;

import java.util.UUID;

@Getter
public class CommitDirectoryCommand {

    private final UUID callerId;
    private final String path;
    private final String name;

    public CommitDirectoryCommand(UUID callerId, String path, String name) {
        this.callerId = callerId;
        this.path = File.nfc(path);
        this.name = File.nfc(name);
    }
}
