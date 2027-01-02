package com.vellumhub.engagement_service.module.rating.infrastructure;

import com.vellumhub.engagement_service.module.rating.domain.exception.ReadingRatingConflict;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.engagement_service.module.rating.domain.port.ReadingRatingRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcReadingRatingRepository implements ReadingRatingRepository {
    private final JdbcTemplate jdbc;

    public JdbcReadingRatingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Review> find(UUID user, UUID book, UUID reading) {
        return jdbc.query("""
                SELECT CASE WHEN r.reading_id=h.reading_id THEN r.stars ELSE h.stars END AS stars,
                       CASE WHEN r.reading_id=h.reading_id THEN r.review ELSE h.review END AS review
                FROM reading_rating h JOIN rating r ON r.id=h.rating_id
                WHERE r.user_id=? AND r.book_id=? AND h.reading_id=?
                """, (rs, i) -> new Review(rs.getInt("stars"), rs.getString("review")), user, book, reading)
                .stream().findFirst();
    }

    @Override
    public Optional<Parent> lockBookRating(UUID user, UUID book) {
        // The parent row may not exist yet. Serialize the first two concurrent ratings too.
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 1))",
                (RowCallbackHandler) row -> {}, user + ":" + book);
        return jdbc.query("SELECT id,reading_id FROM rating WHERE user_id=? AND book_id=? FOR UPDATE",
                (rs, i) -> new Parent(rs.getLong("id"), rs.getObject("reading_id", UUID.class)), user, book)
                .stream().findFirst();
    }

    @Override
    public void snapshotCurrent(long id) {
        jdbc.update("""
                UPDATE reading_rating h SET stars=r.stars, review=r.review FROM rating r
                WHERE r.id=? AND h.rating_id=r.id AND h.reading_id=r.reading_id
                """, id);
    }

    @Override
    public void saveReview(UUID reading, long id, Review input) {
        int changed = jdbc.update("""
                INSERT INTO reading_rating(reading_id,rating_id,stars,review) VALUES (?,?,?,?)
                ON CONFLICT(reading_id) DO UPDATE SET stars=excluded.stars, review=excluded.review
                WHERE reading_rating.rating_id=excluded.rating_id
                """, reading, id, input.stars(), input.review());
        if (changed != 1) {
            throw new ReadingRatingConflict("Reading already assigned");
        }
    }

    @Override
    public void selectCurrent(UUID reading, long id) {
        // A pointer-only change must not advance the Avro revision without emitting an event.
        jdbc.update("UPDATE rating SET reading_id=? WHERE id=?", reading, id);
    }

    @Override
    public void purge(UUID userId, UUID readingId) {
        jdbc.update("UPDATE rating SET reading_id=NULL WHERE user_id=? AND reading_id=?", userId, readingId);
        jdbc.update("""
                DELETE FROM reading_rating WHERE reading_id=?
                AND rating_id IN (SELECT id FROM rating WHERE user_id=?)
                """, readingId, userId);
    }
}
