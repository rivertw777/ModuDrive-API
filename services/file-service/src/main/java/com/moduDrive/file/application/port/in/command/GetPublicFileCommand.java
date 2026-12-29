package com.moduDrive.file.application.port.in.command;

import lombok.Getter;

@Getter
public class GetPublicFileCommand {

    // 잘못된 형식이 500이 아니라 틀린 값과 같은 답이 되도록 String으로 받는다
    private final String fileId;
    private final String key;

    public GetPublicFileCommand(String fileId, String key) {
        this.fileId = fileId;
        this.key = key;
    }
}
