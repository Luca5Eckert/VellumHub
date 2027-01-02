-- Preserve the aggregate identity, revision and unique (user_id,book_id) used by Recommendation.
ALTER TABLE rating ADD COLUMN reading_id UUID;
CREATE TABLE reading_rating (
    reading_id UUID PRIMARY KEY,
    rating_id BIGINT NOT NULL REFERENCES rating(id) ON DELETE CASCADE,
    stars INTEGER NOT NULL CHECK (stars BETWEEN 0 AND 5),
    review VARCHAR(1000)
);
CREATE INDEX idx_reading_rating_parent ON reading_rating(rating_id);
