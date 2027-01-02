package com.vellumhub.engagement_service.module.reading_diary.domain.port;

import java.util.List;
import java.util.UUID;

public interface ReadingAccess {
    int pageCount(UUID readingId, String accessToken);
    List<UUID> history(UUID bookId, String accessToken);
}
