package com.vellumhub.engagement_service.module.rating.domain.port;

import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import java.util.Optional;
import java.util.UUID;

public interface ReadingRatingRepository {
    record Parent(long id, UUID readingId) {}

    Optional<Review> find(UUID user, UUID book, UUID reading);
    Optional<Parent> lockBookRating(UUID user, UUID book);
    void snapshotCurrent(long id);
    void saveReview(UUID reading, long id, Review input);
    void selectCurrent(UUID reading, long id);
    void purge(UUID userId, UUID readingId);
}
