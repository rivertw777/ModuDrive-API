package com.moduDrive.file.application.port.in.command;

import lombok.Getter;

@Getter
public class GetPublicFileCommand {

    // Raw strings, so a malformed value fails like a wrong one, not as a 500.
    private final String fileId;
    private final String key;

    public GetPublicFileCommand(String fileId, String key) {
        this.fileId = fileId;
        this.key = key;
    }
}
