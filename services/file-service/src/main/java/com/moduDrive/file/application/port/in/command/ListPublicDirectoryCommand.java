package com.moduDrive.file.application.port.in.command;

import lombok.Getter;

@Getter
public class ListPublicDirectoryCommand {

    private final String fileId;
    private final String key;

    public ListPublicDirectoryCommand(String fileId, String key) {
        this.fileId = fileId;
        this.key = key;
    }
}
