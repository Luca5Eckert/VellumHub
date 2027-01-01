package com.vellumhub.engagement_service.module.reading_diary.application;

import com.vellumhub.engagement_service.module.reading_diary.application.ReadingInsights.*;
import com.vellumhub.engagement_service.module.reading_diary.infrastructure.ReadingInsightsStore;
import com.vellumhub.security.jwt.JwtAccessToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/me")
@SecurityRequirement(name = "oauth2", scopes = "engagement:read")
public class ReadingInsightsController {
    private final ReadingInsightsStore store;

    public ReadingInsightsController(ReadingInsightsStore store) {
        this.store = store;
    }

    @GetMapping("/reading-activity")
    @Operation(summary = "List private reading activity", tags = "Reading Insights")
    public Activity readingActivity(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                    @RequestParam String tz, @RequestParam(required = false) String type,
                                    @RequestParam(required = false) UUID bookId,
                                    @RequestParam(required = false) String cursor,
                                    @RequestParam(defaultValue = "20") int limit, @AuthenticationPrincipal Jwt jwt) {
        ReadingDiaryController.validateLimit(limit);
        if (from.getYear() < 2 || to.getYear() > 9998 || to.isBefore(from) || to.isAfter(from.plusDays(365))) {
            throw bad("Expected 1 to 366 days");
        }
        var rows = store.activity(JwtAccessToken.userId(jwt), from, to.plusDays(1), zone(tz),
                type, bookId, ReadingDiaryController.decode(cursor), limit + 1);
        var days = new ArrayList<Day>();
        for (var row : rows.stream().limit(limit).toList()) {
            if (days.isEmpty() || !days.getLast().date().equals(row.date())) {
                days.add(new Day(row.date(), row.pages(), new ArrayList<>()));
            }
            days.getLast().entries().add(row.entry());
        }
        if (rows.size() <= limit) return new Activity(days, null);
        var last = rows.get(limit - 1).entry();
        return new Activity(days, ReadingDiaryController.encode(new ReadingDiary.Cursor(last.readAt(), last.id())));
    }

    @GetMapping("/reading-stats")
    @Operation(summary = "Summarize private reading activity", tags = "Reading Insights")
    public Stats readingStats(@RequestParam String period, @RequestParam LocalDate date, @RequestParam String tz,
                              @AuthenticationPrincipal Jwt jwt) {
        boolean yearly = "year".equals(period);
        if ((!yearly && !"month".equals(period)) || date.getYear() < 2 || date.getYear() > 9998) {
            throw bad("Invalid period or date");
        }
        LocalDate start = yearly ? date.withDayOfYear(1) : date.withDayOfMonth(1);
        int months = yearly ? 12 : 1;
        return ReadingInsights.summarize(store.daily(JwtAccessToken.userId(jwt), start.minusMonths(months),
                start.plusMonths(months), zone(tz)), start, date, yearly);
    }

    private static ZoneId zone(String tz) {
        if (!ZoneId.getAvailableZoneIds().contains(tz)) throw bad("Expected an IANA time zone");
        return ZoneId.of(tz);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
