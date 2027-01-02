package com.vellumhub.engagement_service.module.reading_diary.domain.model;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

public record ReadingWindow(LocalDate from, LocalDate to, ZoneId zone) {
    private static final Set<String> ZONES = ZoneId.getAvailableZoneIds();

    public ReadingWindow {
        if (from.getYear() < 2 || to.getYear() > 9998 || to.isBefore(from) || to.isAfter(from.plusDays(365))) {
            throw new InvalidDiaryInput("Expected 1 to 366 days");
        }
        if (zone == null || !ZONES.contains(zone.getId())) {
            throw new InvalidDiaryInput("Expected an IANA time zone");
        }
    }

    public static ZoneId timeZone(String tz) {
        if (tz == null || !ZONES.contains(tz)) {
            throw new InvalidDiaryInput("Expected an IANA time zone");
        }
        return ZoneId.of(tz);
    }

    public LocalDate until() {
        return to.plusDays(1);
    }

    public static ReadingWindow containing(String period, LocalDate date, String tz) {
        LocalDate start = switch (period) {
            case "year" -> date.withDayOfYear(1);
            case "month" -> date.withDayOfMonth(1);
            default -> throw new InvalidDiaryInput("Invalid period");
        };
        int length = period.equals("year") ? date.lengthOfYear() : date.lengthOfMonth();
        return new ReadingWindow(start, start.plusDays(length - 1), timeZone(tz));
    }
}
