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
        /** S3 as the browser reaches it, for presigned URLs. Blank = real S3. */
        private String publicEndpoint;
        private String bucket = "modudrive";
        private String accessKey;
        private String secretKey;
        private String region = "ap-northeast-2";
        /** The SDK has no timeouts by default. */
        private Duration apiCallAttemptTimeout = Duration.ofSeconds(5);
        private Duration apiCallTimeout = Duration.ofSeconds(15);
    }
}
