package com.moduDrive.storage.application.port.out;

public interface PresignBlockUploadPort {

    String presignUpload(String key, int size, String hash);
}
