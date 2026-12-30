package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.exception.FileExceptionCase;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

record RecencyCursor(LocalDateTime createdAt, UUID id) {

    /** 모든 행보다 앞서므로 첫 페이지에 별도 쿼리가 필요 없다 */
    private static final RecencyCursor START = new RecencyCursor(LocalDateTime.of(9999, 12, 31, 0, 0), new UUID(-1, -1));

    static RecencyCursor decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return START;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
            return new RecencyCursor(LocalDateTime.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
    }

    String encode() {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((createdAt + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    /** 다음 페이지가 있으면 {@code rows}가 {@code limit}보다 한 행 많다 */
    static <E, T> CursorPage<T> page(List<E> rows, int limit, Function<E, RecencyCursor> position, Function<E, T> mapper) {
        List<E> content = rows.stream().limit(limit).toList();
        String next = rows.size() > limit ? position.apply(content.getLast()).encode() : null;
        return new CursorPage<>(content.stream().map(mapper).toList(), next);
    }
}
