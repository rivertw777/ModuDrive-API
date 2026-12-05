package com.moduDrive.file.application.port.in.command;

import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileVersion.FileVersionFileSize;
import com.moduDrive.file.domain.model.FileVersion.FileVersionHashes;
import com.moduDrive.file.domain.model.FileVersion.FileVersionUploadId;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
public class CommitFileUploadCommand {

    private final UUID callerId;
    private final String path;
    private final String name;
    private final FileVersionUploadId uploadId;
    private final FileVersionFileSize fileSize;
    private final FileVersionHashes blocklist;

    public CommitFileUploadCommand(UUID callerId, String path, String name, UUID uploadId, long fileSize,
                                   List<String> blocklist) {
        this.callerId = callerId;
        this.path = File.nfc(path);
        this.name = File.nfc(name);
        this.uploadId = new FileVersionUploadId(uploadId);
        this.fileSize = new FileVersionFileSize(fileSize);
        this.blocklist = new FileVersionHashes(List.copyOf(blocklist));
    }
}
