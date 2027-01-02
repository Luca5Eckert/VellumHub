package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingWindow;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;

@Service
public class GetReadingStatsUseCase {
    private final ReadingInsightsQuery store;

    public GetReadingStatsUseCase(ReadingInsightsQuery store) {
        this.store = store;
    }

    public Stats execute(UUID user, String period, LocalDate date, String tz) {
        var window = ReadingWindow.containing(period, date, tz);
        boolean yearly = "year".equals(period);
        LocalDate previous = window.from().minusMonths(yearly ? 12 : 1);
        var rows = store.daily(user, previous, window.until(), window.zone());
        return ReadingInsights.summarize(rows, window.from(), date, yearly);
    }
}
