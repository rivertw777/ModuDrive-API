package com.moduDrive.storage.application.port.out;

import java.util.Optional;

public interface ArchiveTokenPort {

    String issue(ArchiveRequest request);

    Optional<ArchiveRequest> redeem(String token);
}
