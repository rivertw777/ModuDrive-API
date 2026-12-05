package com.moduDrive.storage.domain.model;

import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/** A block is stored once per owner under the SHA-256 of its raw bytes. */
public final class Blocks {

    /** How long after its upload URL was signed a block can be committed. */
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

    /** As S3 reports it ({@code x-amz-checksum-sha256}). */
    public static String sha256Base64(String hash) {
        return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hash));
    }
}
