package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingWindow;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;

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
        var window = new ReadingWindow(query.from(), query.to(), ReadingWindow.timeZone(query.tz()));
        var rows = store.activity(query.user(), window.from(), window.until(), window.zone(),
                query.type(), query.bookId(), DiaryPagination.decode(query.cursor()), limit + 1);
        var days = new ArrayList<Day>();
        for (var row : rows.stream().limit(limit).toList()) {
            if (days.isEmpty() || !days.getLast().date().equals(row.date())) {
                days.add(new Day(row.date(), row.pages(), new ArrayList<>()));
            }
            days.getLast().entries().add(row.entry());
        }
        if (rows.size() <= limit) return new Activity(days, null);
        var last = rows.get(limit - 1).entry();
        return new Activity(days, DiaryPagination.encode(new ReadingDiary.Cursor(last.readAt(), last.id())));
    }
}
