package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.InvalidDiaryInput;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Cursor;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

final class DiaryPagination {
    private static final Instant EARLIEST = Instant.parse("0001-01-01T00:00:00Z");

    private DiaryPagination() {}

    static void validateLimit(int limit) {
        if (limit < 1 || limit > 100) {
            throw new InvalidDiaryInput("Limit must be between 1 and 100");
        }
    }

    static String encode(Cursor cursor) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                (cursor.time() + "," + cursor.id()).getBytes(StandardCharsets.UTF_8));
    }

    static Cursor decode(String value) {
        if (value == null) {
            return null;
        }
        try {
            if (value.length() > 160) {
                throw new IllegalArgumentException();
            }
            var parts = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split(",", -1);
            if (parts.length != 2 || !isEntryId(parts[1])) {
                throw new IllegalArgumentException();
            }
            var time = Instant.parse(parts[0]);
            if (time.isBefore(EARLIEST) || time.isAfter(Instant.now())) {
                throw new IllegalArgumentException();
            }
            return new Cursor(time, parts[1]);
        } catch (IllegalArgumentException | DateTimeParseException malformed) {
            throw new InvalidDiaryInput("Invalid diary cursor");
        }
    }

    private static boolean isEntryId(String value) {
        if (value.startsWith("n:")) {
            String id = value.substring(2);
            return UUID.fromString(id).toString().equals(id);
        }
        if (value.startsWith("p:")) {
            String id = value.substring(2);
            return Long.toString(Long.parseLong(id)).equals(id) && !id.startsWith("-");
        }
        return false;
    }
}
