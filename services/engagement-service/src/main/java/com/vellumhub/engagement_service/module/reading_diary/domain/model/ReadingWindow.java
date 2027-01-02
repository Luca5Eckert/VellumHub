package com.vellumhub.engagement_service.module.reading_diary.domain.model;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Set;

public record ReadingWindow(LocalDate from, LocalDate to, String tz) {
    private static final Set<String> ZONES = ZoneId.getAvailableZoneIds();
    private static final int MAX_DAYS = 366;

    public ReadingWindow {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (from.getYear() < 2 || to.getYear() > 9998 || days < 1 || days > MAX_DAYS) {
            throw new InvalidDiaryInput("Expected 1 to 366 days");
        }
        if (tz == null || !ZONES.contains(tz)) {
            throw new InvalidDiaryInput("Expected an IANA time zone");
        }
    }

    public ZoneId zone() {
        return ZoneId.of(tz);
    }

    public static ReadingWindow containing(String period, LocalDate date, String tz) {
        return switch (period) {
            case "year" -> {
                var year = Year.from(date);
                yield new ReadingWindow(year.atDay(1), year.atDay(year.length()), tz);
            }
            case "month" -> {
                var month = YearMonth.from(date);
                yield new ReadingWindow(month.atDay(1), month.atEndOfMonth(), tz);
            }
            default -> throw new InvalidDiaryInput("Invalid period");
        };
    }

    public LocalDate until() {
        return to.plusDays(1);
    }
}
