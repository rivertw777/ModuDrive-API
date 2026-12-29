package com.moduDrive.storage.application.port.in.usecase;

import com.moduDrive.storage.application.port.in.command.DownloadFileCommand;

public interface DownloadFileUseCase {

    byte[] download(DownloadFileCommand command);

    /** {@code end}가 null이면 끝까지이며, 요청보다 짧게 돌려줄 수 있다 */
    RangeContent viewRange(DownloadFileCommand command, long start, Long end);
}
