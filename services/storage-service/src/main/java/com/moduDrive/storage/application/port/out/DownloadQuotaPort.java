package com.moduDrive.storage.application.port.out;

public interface DownloadQuotaPort {

    /** The first request of a window always passes, so a file larger than the quota still downloads. */
    void checkWithinQuota(String scope, String fileKey);

    /** Call it in a {@code finally} so an aborted transfer is charged only what was sent. */
    void recordUsage(String scope, String fileKey, long bytes);
}
