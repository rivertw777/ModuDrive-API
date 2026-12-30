package com.moduDrive.storage.application.port.in.usecase;

import com.moduDrive.storage.application.port.in.command.PrepareArchiveCommand;

public interface PrepareArchiveUseCase {

    /** 다운로드가 깨지는 대신 JSON으로 답하도록 오류를 여기서 드러낸다 */
    String prepare(PrepareArchiveCommand command);
}
