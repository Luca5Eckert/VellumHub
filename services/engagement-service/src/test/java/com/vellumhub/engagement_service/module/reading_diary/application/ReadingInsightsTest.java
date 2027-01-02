package com.vellumhub.engagement_service.module.reading_diary.application;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.Daily;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery;
import org.junit.jupiter.api.Test;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.*;
import com.vellumhub.engagement_service.module.reading_diary.application.use_case.GetReadingStatsUseCase;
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
        var store = mock(ReadingInsightsQuery.class);
        var stats = new GetReadingStatsUseCase(store);
        assertThatThrownBy(() -> stats.execute(UUID.randomUUID(), "month", start, "Nowhere/City"))
                .isInstanceOf(InvalidDiaryInput.class);
        assertThatThrownBy(() -> stats.execute(UUID.randomUUID(), "week", start, "UTC"))
                .isInstanceOf(InvalidDiaryInput.class);
        verifyNoInteractions(store);
    }

    @Test void acceptsLeapYearAndRejectsAnExtraDayOrReversedRange() {
        var year = ReadingWindow.containing("year", start, "America/Sao_Paulo");
        assertThat(year.until()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThatThrownBy(() -> new ReadingWindow(year.from(), year.until(), year.zone()))
                .isInstanceOf(InvalidDiaryInput.class);
        assertThatThrownBy(() -> new ReadingWindow(year.to(), year.from(), year.zone()))
                .isInstanceOf(InvalidDiaryInput.class);
    }

    @Test void validatesNotesAgainstBookAndReadingTime() {
        var now = java.time.Instant.EPOCH;
        var draft = new NoteDraft(ReadingDiary.NoteType.NOTE, 12, "  text  ", null);
        assertThat(draft.create(12, now).text()).isEqualTo("text");
        assertThatThrownBy(() -> draft.create(11, now)).isInstanceOf(InvalidDiaryInput.class);
        var future = new NoteDraft(ReadingDiary.NoteType.QUOTE, 1, "text", now.plusSeconds(1));
        assertThatThrownBy(() -> future.create(12, now)).isInstanceOf(InvalidDiaryInput.class);
        assertThatThrownBy(() -> future.edit(UUID.randomUUID(), 12)).isInstanceOf(InvalidDiaryInput.class);
    }
}
