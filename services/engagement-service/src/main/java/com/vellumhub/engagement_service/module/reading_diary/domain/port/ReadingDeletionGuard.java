package com.vellumhub.engagement_service.module.reading_diary.domain.port;

import java.util.UUID;

public interface ReadingDeletionGuard {
    boolean lockAndIsDeleted(UUID readingId);
}
