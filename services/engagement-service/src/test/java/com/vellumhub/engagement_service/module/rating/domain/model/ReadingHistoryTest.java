package com.vellumhub.engagement_service.module.rating.domain.model;

import com.vellumhub.engagement_service.module.rating.domain.exception.RatingDomainException;
import com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException;
import com.vellumhub.engagement_service.module.rating.domain.exception.ReadingRatingConflict;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class ReadingHistoryTest {
    private final UUID first = UUID.randomUUID();
    private final UUID last = UUID.randomUUID();
    private final ReadingHistory history = new ReadingHistory(List.of(last, first));

    @Test void onlyTheNewestRatedReadingRepresentsTheBook() {
        assertThat(history.shouldRepresentBook(first, null)).isTrue();
        assertThat(history.shouldRepresentBook(last, first)).isTrue();
        assertThat(history.shouldRepresentBook(last, last)).isTrue();
        assertThat(history.shouldRepresentBook(first, last)).isFalse();
    }

    @Test void distinguishesForeignReadingsFromStaleHistory() {
        var unknown = UUID.randomUUID();
        assertThatThrownBy(() -> history.shouldRepresentBook(unknown, last))
                .isInstanceOf(RatingNotFoundException.class);
        assertThatThrownBy(() -> history.shouldRepresentBook(first, unknown))
                .isInstanceOf(ReadingRatingConflict.class);
    }

    @Test void enforcesReviewConstraintsOutsideHttp() {
        assertThat(new Review(0, null).review()).isEmpty();
        assertThat(new Review(5, "a".repeat(1000)).review()).hasSize(1000);
        assertThatThrownBy(() -> new Review(6, "")).isInstanceOf(RatingDomainException.class);
        assertThatThrownBy(() -> new Review(-1, "")).isInstanceOf(RatingDomainException.class);
        assertThatThrownBy(() -> new Review(4, "a".repeat(1001))).isInstanceOf(RatingDomainException.class);
    }
}
