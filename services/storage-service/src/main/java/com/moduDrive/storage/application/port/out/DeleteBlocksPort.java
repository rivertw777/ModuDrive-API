package com.moduDrive.storage.application.port.out;

import java.time.Instant;

public interface DeleteBlocksPort {

    /** {@code decidedAt} 이후에 쓰인 블록은 새 업로드의 것이므로 남긴다 */
    void deleteUnlessRewritten(String key, Instant decidedAt);
}
