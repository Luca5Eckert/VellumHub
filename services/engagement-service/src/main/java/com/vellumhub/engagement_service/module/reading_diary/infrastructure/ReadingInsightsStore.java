package com.vellumhub.engagement_service.module.reading_diary.infrastructure;

import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingInsightsQuery;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Cursor;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.*;
import java.util.List;
import java.util.UUID;

@Repository
public class ReadingInsightsStore implements ReadingInsightsQuery {
    private final JdbcTemplate jdbc;

    public ReadingInsightsStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> activity(UUID user, LocalDate from, LocalDate until, ZoneId zone,
                              String type, UUID book, Cursor cursor, int limit) {
        var time = cursor == null ? null : cursor.time().atOffset(ZoneOffset.UTC);
        return jdbc.query("""
                WITH filtered AS (
                    SELECT *, (at_time AT TIME ZONE ?)::date AS day
                    FROM reading_activity
                    WHERE user_id=? AND at_time >= ? AND at_time < ?
                      AND (?::text IS NULL OR type=?) AND (?::uuid IS NULL OR book_id=?)
                ), daily AS (
                    SELECT *, sum(coalesce(delta,0)) OVER (PARTITION BY day) AS pages FROM filtered
                )
                SELECT * FROM daily
                WHERE ?::timestamptz IS NULL OR (at_time,id) < (?::timestamptz,?)
                ORDER BY at_time DESC,id DESC LIMIT ?
                """, (rs, i) -> new Row(rs.getObject("day", LocalDate.class), rs.getLong("pages"),
                new Entry(rs.getString("id"), rs.getObject("reading_id", UUID.class),
                        rs.getObject("book_id", UUID.class), rs.getString("type"), rs.getObject("page", Integer.class),
                        rs.getObject("delta", Integer.class), rs.getString("note_text"),
                        rs.getObject("at_time", OffsetDateTime.class).toInstant())),
                zone.getId(), user, from.atStartOfDay(zone).toOffsetDateTime(), until.atStartOfDay(zone).toOffsetDateTime(),
                type, type, book, book, time, time, cursor == null ? null : cursor.id(), limit);
    }

    public List<Daily> daily(UUID user, LocalDate from, LocalDate until, ZoneId zone) {
        return jdbc.query("""
                SELECT (coalesce(e.read_at,e.timestamp) AT TIME ZONE ?)::date AS day,
                       coalesce(nullif(split_part(b.genres, ',', 1),''),'Sem gênero') AS genre,
                       coalesce(sum(e.page_delta),0) AS pages,
                       count(DISTINCT e.reading_session_id) FILTER (WHERE e.type='COMPLETED') AS completed
                FROM reading_session_entries e LEFT JOIN book_snapshot b ON b.book_id=e.book_snapshot_book_id
                WHERE e.user_id=? AND coalesce(e.read_at,e.timestamp) >= ? AND coalesce(e.read_at,e.timestamp) < ?
                GROUP BY 1,2
                """, (rs, i) -> new Daily(rs.getObject("day", LocalDate.class), rs.getString("genre"),
                rs.getLong("pages"), rs.getLong("completed")), zone.getId(), user,
                from.atStartOfDay(zone).toOffsetDateTime(), until.atStartOfDay(zone).toOffsetDateTime());
    }
}
