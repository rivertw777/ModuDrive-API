package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.exception.FileExceptionCase;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.ScrollPosition;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 다른 정렬의 커서를 거절할 수 있도록 토큰에 {@link DirectorySort}를 담는다 */
final class DirectoryCursorCodec {

    private static final JsonMapper JSON = new JsonMapper();
    private static final TypeReference<Map<String, List<String>>> SHAPE = new TypeReference<>() {};
    private static final String SORT_KEY = "_sort";
    private static final int MAX_CURSOR_LENGTH = 512;

    private DirectoryCursorCodec() {
    }

    static ScrollPosition decode(String cursor, DirectorySort sort) {
        if (cursor == null || cursor.isBlank()) {
            return ScrollPosition.keyset();
        }
        if (cursor.length() > MAX_CURSOR_LENGTH) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
        Map<String, List<String>> raw;
        try {
            raw = JSON.readValue(Base64.getUrlDecoder().decode(cursor), SHAPE);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
        List<String> taggedSort = raw.remove(SORT_KEY);
        if (taggedSort == null || taggedSort.size() != 2 || !sort.name().equals(taggedSort.get(1))) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
        if (raw.isEmpty()) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
        Map<String, Object> keys = new LinkedHashMap<>();
        try {
            raw.forEach((key, tagged) -> keys.put(key, revive(tagged.get(0), tagged.get(1))));
        } catch (RuntimeException e) {
            throw new BusinessException(FileExceptionCase.INVALID_CURSOR);
        }
        return ScrollPosition.forward(keys);
    }

    static String encode(ScrollPosition position, DirectorySort sort) {
        if (!(position instanceof KeysetScrollPosition keyset)) {
            throw new IllegalStateException("expected a keyset scroll position, got " + position);
        }
        Map<String, List<String>> raw = new LinkedHashMap<>();
        keyset.getKeys().forEach((key, value) -> raw.put(key, tag(value)));
        raw.put(SORT_KEY, List.of("string", sort.name()));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(JSON.writeValueAsBytes(raw));
    }

    private static List<String> tag(Object value) {
        return switch (value) {
            case null -> List.of("null", "");
            case Boolean b -> List.of("bool", b.toString());
            case UUID u -> List.of("uuid", u.toString());
            case LocalDateTime dt -> List.of("datetime", dt.toString());
            default -> List.of("string", value.toString());
        };
    }

    private static Object revive(String type, String value) {
        return switch (type) {
            case "null" -> null;
            case "bool" -> Boolean.parseBoolean(value);
            case "uuid" -> UUID.fromString(value);
            case "datetime" -> LocalDateTime.parse(value);
            default -> value;
        };
    }
}
