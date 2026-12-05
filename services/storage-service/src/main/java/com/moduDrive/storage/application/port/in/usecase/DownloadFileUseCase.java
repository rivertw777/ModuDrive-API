package com.moduDrive.storage.application.port.in.usecase;

import com.moduDrive.storage.application.port.in.command.DownloadFileCommand;

public interface DownloadFileUseCase {

    byte[] download(DownloadFileCommand command);

    /** {@code end} null means to the end. The slice may be shorter than asked for. */
    RangeContent viewRange(DownloadFileCommand command, long start, Long end);
}
