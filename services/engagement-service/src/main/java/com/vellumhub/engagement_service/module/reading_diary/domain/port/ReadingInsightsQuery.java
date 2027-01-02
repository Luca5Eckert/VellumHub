package com.vellumhub.engagement_service.module.reading_diary.domain.port;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Cursor;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import java.time.*;
import java.util.*;

public interface ReadingInsightsQuery {
    record Row(LocalDate date, long pages, Entry entry) {}

    List<Row> activity(UUID user, LocalDate from, LocalDate until, ZoneId zone,
                       String type, UUID book, Cursor cursor, int limit);
    List<Daily> daily(UUID user, LocalDate from, LocalDate until, ZoneId zone);
}
