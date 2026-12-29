package com.moduDrive.file.application.port.in.command;

import lombok.Getter;

import java.util.UUID;

@Getter
public class ListSharedWithMeCommand {

    private final UUID sharedWithUserId;
    private final String cursor;
    private final int limit;

    public ListSharedWithMeCommand(UUID sharedWithUserId, String cursor, int limit) {
        this.sharedWithUserId = sharedWithUserId;
        this.cursor = cursor;
        this.limit = ListDirectoryCommand.clampLimit(limit);
    }
}
