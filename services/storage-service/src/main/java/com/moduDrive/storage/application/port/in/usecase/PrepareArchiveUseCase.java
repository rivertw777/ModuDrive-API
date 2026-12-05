package com.moduDrive.storage.application.port.in.usecase;

import com.moduDrive.storage.application.port.in.command.PrepareArchiveCommand;

public interface PrepareArchiveUseCase {

    /** Errors surface here as JSON, not as a broken browser download. */
    String prepare(PrepareArchiveCommand command);
}
