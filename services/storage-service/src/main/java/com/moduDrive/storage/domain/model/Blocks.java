package com.moduDrive.storage.domain.model;

import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/** 같은 내용의 블록은 소유자마다 한 번만 저장한다 */
public final class Blocks {

    /** URL을 서명한 뒤 이 시간 안에 커밋해야 한다 */
    public static final Duration UPLOAD_TTL = Duration.ofHours(24);

    public static final Duration UPLOAD_URL_TTL = Duration.ofHours(1);

    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private Blocks() {
    }

    public static String key(UUID ownerId, String hash) {
        return "blocks/" + ownerId + "/" + hash;
    }

    public static boolean isHash(String hash) {
        return hash != null && HASH.matcher(hash).matches();
    }

    /** S3가 {@code x-amz-checksum-sha256}으로 주는 형식이다 */
    public static String sha256Base64(String hash) {
        return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hash));
    }
}
