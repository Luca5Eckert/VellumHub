package com.vellumhub.engagement_service.module.reading_diary.domain.port;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.*;
import java.util.*;

public interface DiaryRepository {
    List<Entry> entries(UUID userId, UUID readingId, Cursor cursor, int limit);
    Note create(UUID userId, UUID readingId, Note note);
    Optional<Note> update(UUID userId, UUID readingId, Note note);
    boolean delete(UUID userId, UUID readingId, UUID noteId);
    void purge(UUID userId, UUID readingId);
}
