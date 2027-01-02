package com.vellumhub.engagement_service.module.rating.application.use_case;

import com.vellumhub.engagement_service.module.rating.application.event.RatingEventRecorder;
import com.vellumhub.engagement_service.module.rating.domain.command.CreateRatingCommand;
import com.vellumhub.engagement_service.module.rating.domain.command.UpdateRatingCommand;
import com.vellumhub.engagement_service.module.rating.domain.use_case.CreateRatingUseCase;
import com.vellumhub.engagement_service.module.rating.domain.use_case.UpdateRatingUseCase;
import com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException;
import com.vellumhub.engagement_service.module.rating.domain.model.ReadingHistory;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.engagement_service.module.rating.domain.port.ReadingRatingRepository;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingDeletionGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class SaveReadingRatingUseCase {
    private final ReadingRatingRepository ratings;
    private final CreateRatingUseCase create;
    private final UpdateRatingUseCase update;
    private final RatingEventRecorder events;
    private final ReadingDeletionGuard guard;

    public SaveReadingRatingUseCase(ReadingRatingRepository ratings, CreateRatingUseCase create,
                                    UpdateRatingUseCase update, RatingEventRecorder events,
                                    ReadingDeletionGuard guard) {
        this.ratings = ratings;
        this.create = create;
        this.update = update;
        this.events = events;
        this.guard = guard;
    }

    @Transactional
    public Review execute(UUID user, UUID book, UUID reading, ReadingHistory history, Review input) {
        history.requireOwned(reading);
        if (guard.lockAndIsDeleted(reading)) {
            throw new RatingNotFoundException("Reading not found");
        }

        var parent = ratings.lockBookRating(user, book);
        if (parent.isEmpty()) {
            var rating = create.execute(new CreateRatingCommand(user, book, input.stars(), input.review()));
            events.created(rating);
            ratings.saveReview(reading, rating.getId(), input);
            ratings.selectCurrent(reading, rating.getId());
            return input;
        }

        long id = parent.get().id();
        boolean current = history.shouldRepresentBook(reading, parent.get().readingId());
        // Preserve book-level edits before a different reading becomes current.
        ratings.snapshotCurrent(id);
        ratings.saveReview(reading, id, input);
        if (current) {
            events.updated(update.execute(new UpdateRatingCommand(id, input.stars(), input.review()), user));
            ratings.selectCurrent(reading, id);
        }
        return input;
    }
}
