package com.vellumhub.engagement_service.module.rating.domain.model;

import com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException;
import com.vellumhub.engagement_service.module.rating.domain.exception.ReadingRatingConflict;
import java.util.List;
import java.util.UUID;

public record ReadingHistory(List<UUID> newestFirst) {
    public ReadingHistory {
        newestFirst = List.copyOf(newestFirst);
    }

    public void requireOwned(UUID reading) {
        if (!newestFirst.contains(reading)) {
            throw new RatingNotFoundException("Reading not found");
        }
    }

    public boolean shouldRepresentBook(UUID candidate, UUID current) {
        requireOwned(candidate);
        if (current == null) return true;
        int index = newestFirst.indexOf(current);
        if (index < 0) {
            throw new ReadingRatingConflict("Refresh reading history");
        }
        return newestFirst.indexOf(candidate) <= index;
    }
}
