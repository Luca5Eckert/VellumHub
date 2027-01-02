package com.vellumhub.engagement_service.module.rating.application.use_case;

import com.vellumhub.engagement_service.module.rating.domain.model.ReadingHistory;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.engagement_service.module.rating.domain.port.ReadingRatingRepository;
import org.springframework.stereotype.Service;
import java.util.Optional;
import java.util.UUID;

@Service
public class GetReadingRatingUseCase {
    private final ReadingRatingRepository ratings;

    public GetReadingRatingUseCase(ReadingRatingRepository ratings) {
        this.ratings = ratings;
    }

    public Optional<Review> execute(UUID user, UUID book, UUID reading, ReadingHistory history) {
        history.requireOwned(reading);
        return ratings.find(user, book, reading);
    }
}
