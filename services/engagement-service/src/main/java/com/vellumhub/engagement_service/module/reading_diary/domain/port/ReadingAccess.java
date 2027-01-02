package com.vellumhub.engagement_service.module.reading_diary.domain.port;

import java.util.UUID;

public interface ReadingAccess {
    int pageCount(UUID readingId, String accessToken);
}
