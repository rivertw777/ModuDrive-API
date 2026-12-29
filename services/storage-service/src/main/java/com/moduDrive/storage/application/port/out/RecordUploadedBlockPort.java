package com.moduDrive.storage.application.port.out;

import java.util.Collection;
import java.util.UUID;

public interface RecordUploadedBlockPort {

    /** URL을 서명하기 전에 호출해야 커밋되지 않은 블록이 S3에 영원히 남지 않는다 */
    void scheduleSweep(UUID ownerId, Collection<String> hashes);

    /** 커밋되지 않은 블록은 드라이브 용량에 잡히지 않아 따로 제한하며, 전부 세거나 하나도 세지 않는다 */
    boolean tryCountUploads(UUID ownerId, int count, int limit);
}
