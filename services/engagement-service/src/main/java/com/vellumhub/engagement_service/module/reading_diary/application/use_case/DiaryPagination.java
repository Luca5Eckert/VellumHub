package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.InvalidDiaryInput;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Cursor;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;

final class DiaryPagination {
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
            if (parts.length != 2 || !parts[1].matches("p:[0-9]{1,19}|n:[0-9a-f-]{36}")) {
                throw new IllegalArgumentException();
            }
            var time = Instant.parse(parts[0]);
            if (time.isBefore(Instant.parse("0001-01-01T00:00:00Z")) || time.isAfter(Instant.now())) {
                throw new IllegalArgumentException();
            }
            return new Cursor(time, parts[1]);
        } catch (IllegalArgumentException | DateTimeParseException malformed) {
            throw new InvalidDiaryInput("Invalid diary cursor");
        }
    }
}
