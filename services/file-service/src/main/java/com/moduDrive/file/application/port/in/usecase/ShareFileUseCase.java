package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ShareFileCommand;
import com.moduDrive.file.domain.model.FileShare;

import java.util.Optional;

public interface ShareFileUseCase {

    /** Empty for a guest invite. */
    Optional<FileShare> shareFile(ShareFileCommand command);
}
