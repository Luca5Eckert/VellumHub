package com.vellumhub.engagement_service.module.reading_diary.infrastructure;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

@Tag("distributed")
@Testcontainers
class ReadingInsightsPostgresTest {
    @Container static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:15-alpine");

    @Test void localMidnightRetroactiveDateAbandonmentReplayAndIsolation() {
        var ds = new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        Flyway.configure().dataSource(ds).load().migrate();
        var jdbc = new JdbcTemplate(ds);
        var store = new ReadingInsightsStore(jdbc);
        var user = UUID.randomUUID();
        var book = UUID.randomUUID();
        var reading = UUID.randomUUID();
        var event = UUID.randomUUID();
        jdbc.update("INSERT INTO book_snapshot(book_id,genres) VALUES (?, 'FICTION')", book);
        for (int i=0; i<2; i++) {
            jdbc.update("""
                    INSERT INTO reading_session_entries(user_id,reading_session_id,book_snapshot_book_id,
                      event_id,type,page_read,page_delta,timestamp,read_at)
                    VALUES (?,?,?,?,'ABANDONED',12,12,'2025-02-04T10:00Z','2025-02-01T01:00Z')
                    ON CONFLICT DO NOTHING
                    """,user,reading,book,event);
        }
        var feb = LocalDate.of(2025,2,1);
        var br = ZoneId.of("America/Sao_Paulo");
        var utc = ZoneId.of("UTC");
        assertThat(store.daily(user,feb,feb.plusMonths(1),br)).isEmpty();
        assertThat(store.daily(user,feb,feb.plusMonths(1),utc)).singleElement().satisfies(day -> {
            assertThat(day.pages()).isEqualTo(12);
            assertThat(day.date()).isEqualTo(feb);
        });
        assertThat(store.activity(user,feb.minusDays(1),feb,br,"ABANDONED",book,null,5))
                .singleElement().satisfies(row -> assertThat(row.pages()).isEqualTo(12));
        assertThat(store.activity(UUID.randomUUID(),feb,feb.plusDays(1),utc,null,null,null,5)).isEmpty();
    }
}
