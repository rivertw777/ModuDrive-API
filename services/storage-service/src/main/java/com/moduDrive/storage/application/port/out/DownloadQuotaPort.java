package com.moduDrive.storage.application.port.out;

public interface DownloadQuotaPort {

    /** 한도보다 큰 파일도 받을 수 있도록 구간의 첫 요청은 항상 통과한다 */
    void checkWithinQuota(String scope, String fileKey);

    /** 중단된 전송도 보낸 만큼만 기록되도록 {@code finally}에서 호출한다 */
    void recordUsage(String scope, String fileKey, long bytes);
}
