package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingWindow;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Cursor;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery.Row;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;

@Service
public class GetReadingActivityUseCase {
    private final ReadingInsightsQuery store;

    public GetReadingActivityUseCase(ReadingInsightsQuery store) {
        this.store = store;
    }

    public record Query(UUID user, LocalDate from, LocalDate to, String tz, String type,
                        UUID bookId, String cursor, int limit) {}

    public Activity execute(Query query) {
        int limit = query.limit();
        DiaryPagination.validateLimit(limit);
        var window = new ReadingWindow(query.from(), query.to(), query.tz());
        var rows = store.activity(query.user(), window.from(), window.until(), window.zone(),
                query.type(), query.bookId(), DiaryPagination.decode(query.cursor()), limit + 1);

        var days = rows.stream().limit(limit)
                .collect(groupingBy(Row::date, LinkedHashMap::new, toList()))
                .values().stream()
                .map(GetReadingActivityUseCase::toDay)
                .toList();
        return new Activity(days, nextCursor(rows, limit));
    }

    private static Day toDay(List<Row> rows) {
        // The query returns the full day total even when pagination splits that day.
        var first = rows.getFirst();
        var entries = rows.stream().map(Row::entry).toList();
        return new Day(first.date(), first.pages(), entries);
    }

    private static String nextCursor(List<Row> rows, int limit) {
        if (rows.size() <= limit) {
            return null;
        }
        var last = rows.get(limit - 1).entry();
        return DiaryPagination.encode(new Cursor(last.readAt(), last.id()));
    }
}
