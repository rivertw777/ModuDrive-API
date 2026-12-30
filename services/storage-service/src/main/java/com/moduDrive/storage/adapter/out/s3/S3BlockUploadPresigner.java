package com.moduDrive.storage.adapter.out.s3;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.storage.application.port.out.PresignBlockUploadPort;
import com.moduDrive.storage.config.StorageProperties;
import com.moduDrive.storage.domain.model.Blocks;
import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** 크기, SHA-256, If-None-Match까지 서명해 다른 내용이나 재전송을 S3가 거절하게 한다 */
@PersistenceAdapter
@RequiredArgsConstructor
class S3BlockUploadPresigner implements PresignBlockUploadPort {

    private final S3Presigner s3Presigner;
    private final StorageProperties properties;

    @Override
    public String presignUpload(String key, int size, String hash) {
        return s3Presigner.presignPutObject(presign -> presign
                .signatureDuration(Blocks.UPLOAD_URL_TTL)
                .putObjectRequest(put -> put
                        .bucket(properties.getS3().getBucket())
                        .key(key)
                        .contentLength((long) size)
                        .checksumSHA256(Blocks.sha256Base64(hash))
                        .ifNoneMatch("*")))
                .url().toString();
    }
}
