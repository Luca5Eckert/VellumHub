package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.*;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.DiaryRepository;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingAccess;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class ListDiaryEntriesUseCase {
    private final DiaryRepository store;
    private final ReadingAccess catalog;

    public ListDiaryEntriesUseCase(DiaryRepository store, ReadingAccess catalog) {
        this.store = store;
        this.catalog = catalog;
    }

    public Entries execute(UUID userId, UUID readingId, String token, String cursor, int limit) {
        DiaryPagination.validateLimit(limit);
        Cursor position = DiaryPagination.decode(cursor);
        catalog.pageCount(readingId, token);
        var entries = store.entries(userId, readingId, position, limit + 1);
        if (entries.size() <= limit) {
            return new Entries(entries, null);
        }
        var last = entries.get(limit - 1);
        return new Entries(entries.subList(0, limit), DiaryPagination.encode(new Cursor(last.readAt(), last.id())));
    }
}
