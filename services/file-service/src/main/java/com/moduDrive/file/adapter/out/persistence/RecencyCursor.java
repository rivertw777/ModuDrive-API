package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.file.application.port.in.usecase.CursorPage;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** A position in a list ordered by {@code created_at desc, id desc}. */
record RecencyCursor(LocalDateTime createdAt, UUID id) {

    /** Sorts before every row, so the first page needs no query of its own. */
    private static final RecencyCursor START = new RecencyCursor(LocalDateTime.of(9999, 12, 31, 0, 0), new UUID(-1, -1));

    static RecencyCursor decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return START;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
            return new RecencyCursor(LocalDateTime.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("invalid cursor", e);
        }
    }

    String encode() {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((createdAt + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    /** {@code rows} holds one row more than {@code limit} when there is a next page. */
    static <E, T> CursorPage<T> page(List<E> rows, int limit, Function<E, RecencyCursor> position, Function<E, T> mapper) {
        List<E> content = rows.stream().limit(limit).toList();
        String next = rows.size() > limit ? position.apply(content.getLast()).encode() : null;
        return new CursorPage<>(content.stream().map(mapper).toList(), next);
    }
}
