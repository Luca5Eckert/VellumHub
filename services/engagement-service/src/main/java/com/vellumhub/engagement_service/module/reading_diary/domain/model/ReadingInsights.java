package com.vellumhub.engagement_service.module.reading_diary.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public final class ReadingInsights {
    private ReadingInsights() {}

    public record Entry(String id, UUID readingId, UUID bookId, String type, Integer page,
                        Integer delta, String text, Instant readAt) {}
    public record Day(LocalDate date, long pages, List<Entry> entries) {}
    public record Activity(List<Day> days, String nextCursor) {}
    public record Bucket(LocalDate date, long pages) {}
    public record Genre(String name, long pages) {}
    public record Stats(long pages, long previousPages, long change, int readingDays, int streak,
                        long completedBooks, List<Bucket> series, List<Genre> genres) {}
    public record Daily(LocalDate date, String genre, long pages, long completed) {}

    public static Stats summarize(List<Daily> rows, LocalDate start, LocalDate anchor, boolean yearly) {
        var series = new TreeMap<LocalDate, Long>();
        for (int i = 0; i < (yearly ? 12 : start.lengthOfMonth()); i++) {
            series.put(yearly ? start.plusMonths(i) : start.plusDays(i), 0L);
        }
        var days = new HashMap<LocalDate, Long>();
        var genres = new HashMap<String, Long>();
        long previous = 0, pages = 0, completed = 0;
        for (var row : rows) {
            if (row.date().isBefore(start)) {
                previous += row.pages();
                continue;
            }
            pages += row.pages();
            completed += row.completed();
            days.merge(row.date(), row.pages(), Long::sum);
            series.merge(yearly ? row.date().withDayOfMonth(1) : row.date(), row.pages(), Long::sum);
            genres.merge(row.genre(), row.pages(), Long::sum);
        }
        int streak = 0;
        while (days.getOrDefault(anchor.minusDays(streak), 0L) > 0) streak++;
        var ranked = genres.entrySet().stream().filter(e -> e.getValue() != 0)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .map(e -> new Genre(e.getKey(), e.getValue())).toList();
        var top = new ArrayList<>(ranked.stream().limit(3).toList());
        if (ranked.size() > 3) top.add(new Genre("Outros", ranked.stream().skip(3).mapToLong(Genre::pages).sum()));
        return new Stats(pages, previous, pages - previous, (int) days.values().stream().filter(p -> p > 0).count(),
                streak, completed, series.entrySet().stream().map(e -> new Bucket(e.getKey(), e.getValue())).toList(), top);
    }
}
