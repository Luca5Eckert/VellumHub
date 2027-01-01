package com.vellumhub.engagement_service.module.rating.application;

import com.vellumhub.engagement_service.module.rating.application.event.RatingEventRecorder;
import com.vellumhub.engagement_service.module.rating.domain.command.CreateRatingCommand;
import com.vellumhub.engagement_service.module.rating.domain.command.UpdateRatingCommand;
import com.vellumhub.engagement_service.module.rating.domain.use_case.CreateRatingUseCase;
import com.vellumhub.engagement_service.module.rating.domain.use_case.UpdateRatingUseCase;
import com.vellumhub.engagement_service.module.reading_diary.infrastructure.ReadingDiaryStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;

@Service
public class ReadingRatings {
    private final JdbcTemplate jdbc;
    private final CreateRatingUseCase create;
    private final UpdateRatingUseCase update;
    private final RatingEventRecorder events;
    private final ReadingDiaryStore diary;

    public ReadingRatings(JdbcTemplate jdbc, CreateRatingUseCase create, UpdateRatingUseCase update,
                          RatingEventRecorder events, ReadingDiaryStore diary) {
        this.jdbc = jdbc;
        this.create = create;
        this.update = update;
        this.events = events;
        this.diary = diary;
    }

    public record Review(int stars, String review) {}
    private record Parent(long id, UUID readingId) {}

    public Optional<Review> find(UUID user, UUID book, UUID reading) {
        return jdbc.query("""
                SELECT CASE WHEN r.reading_id=h.reading_id THEN r.stars ELSE h.stars END AS stars,
                       CASE WHEN r.reading_id=h.reading_id THEN r.review ELSE h.review END AS review
                FROM reading_rating h JOIN rating r ON r.id=h.rating_id
                WHERE r.user_id=? AND r.book_id=? AND h.reading_id=?
                """, (rs,i) -> new Review(rs.getInt("stars"), rs.getString("review")),user,book,reading)
                .stream().findFirst();
    }

    @Transactional
    public void save(UUID user, UUID book, UUID reading, List<UUID> newestFirst, Review input) {
        if (!newestFirst.contains(reading) || diary.lockAndIsDeleted(reading)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reading not found");
        }
        // The parent row may not exist yet. Serialize the first two concurrent ratings too.
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 1))",
                (RowCallbackHandler) row -> {}, user + ":" + book);
        var parent = jdbc.query("SELECT id,reading_id FROM rating WHERE user_id=? AND book_id=? FOR UPDATE",
                (rs,i) -> new Parent(rs.getLong("id"),rs.getObject("reading_id",UUID.class)),user,book)
                .stream().findFirst();
        long id;
        if (parent.isEmpty()) {
            var rating = create.execute(new CreateRatingCommand(user,book,input.stars(),input.review()));
            events.created(rating);
            id = rating.getId();
        } else {
            id = parent.get().id();
            // A book-level PUT may have edited the current review since its last reading-level write.
            jdbc.update("""
                    UPDATE reading_rating h SET stars=r.stars, review=r.review FROM rating r
                    WHERE r.id=? AND h.rating_id=r.id AND h.reading_id=r.reading_id
                    """,id);
        }
        int changed = jdbc.update("""
                INSERT INTO reading_rating(reading_id,rating_id,stars,review) VALUES (?,?,?,?)
                ON CONFLICT(reading_id) DO UPDATE SET stars=excluded.stars, review=excluded.review
                WHERE reading_rating.rating_id=excluded.rating_id
                """, reading,id,input.stars(),input.review());
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Reading already assigned");
        if (parent.isPresent()) {
            var current = parent.get().readingId();
            // A stale list cannot demote a concurrently added, newer reading.
            if (current != null && !newestFirst.contains(current)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Refresh reading history");
            }
            if (current != null && newestFirst.indexOf(reading) > newestFirst.indexOf(current)) return;
            events.updated(update.execute(new UpdateRatingCommand(id,input.stars(),input.review()),user));
        }
        // A pointer-only change must not advance the Avro revision without emitting an event.
        jdbc.update("UPDATE rating SET reading_id=? WHERE id=?",reading,id);
    }
}
