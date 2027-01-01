package com.vellumhub.engagement_service.module.reading_diary.application;

import com.vellumhub.engagement_service.module.reading_diary.application.ReadingInsights.Daily;
import com.vellumhub.engagement_service.module.reading_diary.infrastructure.ReadingInsightsStore;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReadingInsightsTest {
    private final LocalDate start = LocalDate.of(2024, 2, 1);

    @Test void countsPositiveDaysOnlyAndCombinesLongTail() {
        var result = ReadingInsights.summarize(List.of(new Daily(start.minusDays(1),"A",5,0),
                new Daily(start,"A",0,0), new Daily(start.plusDays(1),"B",8,1),
                new Daily(start.plusDays(2),"C",9,0), new Daily(start.plusDays(2),"D",6,0),
                new Daily(start.plusDays(2),"E",4,0)), start, start.plusDays(2), false);
        assertThat(result.pages()).isEqualTo(27);
        assertThat(result.change()).isEqualTo(22);
        assertThat(result.readingDays()).isEqualTo(2);
        assertThat(result.streak()).isEqualTo(2);
        assertThat(result.completedBooks()).isOne();
        assertThat(result.series()).hasSize(29);
        assertThat(result.genres().getLast()).isEqualTo(new ReadingInsights.Genre("Outros",4));
    }

    @Test void emptyYearHasTwelveZeroes() {
        var year = start.withDayOfYear(1);
        var result = ReadingInsights.summarize(List.of(), year, year, true);
        assertThat(result.series()).hasSize(12).allMatch(bucket -> bucket.pages() == 0);
        assertThat(result.streak()).isZero();
    }

    @Test void rejectsInvalidZoneBeforeSql() {
        var store = mock(ReadingInsightsStore.class);
        var jwt = Jwt.withTokenValue("fixture").header("alg","RS256").subject(UUID.randomUUID().toString()).build();
        assertThatThrownBy(() -> new ReadingInsightsController(store).readingStats("month",start,"Nowhere/City",jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(store);
    }
}
