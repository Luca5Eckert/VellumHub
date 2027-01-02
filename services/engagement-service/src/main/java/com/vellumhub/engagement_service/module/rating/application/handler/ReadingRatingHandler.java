package com.vellumhub.engagement_service.module.rating.application.handler;

import com.vellumhub.engagement_service.module.rating.application.use_case.GetReadingRatingUseCase;
import com.vellumhub.engagement_service.module.rating.application.use_case.SaveReadingRatingUseCase;
import com.vellumhub.engagement_service.module.rating.domain.model.ReadingHistory;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingAccess;
import org.springframework.stereotype.Service;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReadingRatingHandler {
    private final ReadingAccess catalog;
    private final GetReadingRatingUseCase get;
    private final SaveReadingRatingUseCase save;

    public ReadingRatingHandler(ReadingAccess catalog, GetReadingRatingUseCase get, SaveReadingRatingUseCase save) {
        this.catalog = catalog;
        this.get = get;
        this.save = save;
    }

    public Optional<Review> find(UUID user, UUID book, UUID reading, String token) {
        var history = new ReadingHistory(catalog.history(book, token));
        return get.execute(user, book, reading, history);
    }

    public Review save(UUID user, UUID book, UUID reading, String token, int stars, String text) {
        var review = new Review(stars, text);
        var history = new ReadingHistory(catalog.history(book, token));
        return save.execute(user, book, reading, history, review);
    }
}
