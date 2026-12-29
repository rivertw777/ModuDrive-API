package com.moduDrive.storage.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    private S3Properties s3 = new S3Properties();

    private long downloadQuotaPerFileBytes = 10L * 1024 * 1024 * 1024;
    private Duration downloadQuotaWindow = Duration.ofHours(24);

    private int downloadReadAhead = 4;

    @Getter
    @Setter
    public static class S3Properties {
        private String endpoint;
        /** 브라우저가 접근하는 S3 주소이며 비어 있으면 실제 S3를 쓴다 */
        private String publicEndpoint;
        private String bucket = "modudrive";
        private String accessKey;
        private String secretKey;
        private String region = "ap-northeast-2";
        /** SDK에는 기본 시간 제한이 없다 */
        private Duration apiCallAttemptTimeout = Duration.ofSeconds(5);
        private Duration apiCallTimeout = Duration.ofSeconds(15);
    }
}
