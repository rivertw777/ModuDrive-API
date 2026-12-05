package com.moduDrive.file.application.port.in.command;

import lombok.Getter;

import java.util.List;

@Getter
public class ResolvePublicArchiveEntriesCommand {

    private final List<String> fileIds;
    private final String key;

    public ResolvePublicArchiveEntriesCommand(List<String> fileIds, String key) {
        this.fileIds = fileIds;
        this.key = key;
    }
}
