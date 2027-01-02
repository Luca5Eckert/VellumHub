package com.vellumhub.engagement_service.module.reading_diary.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public final class ReadingInsights {
    private static final int TOP_GENRES = 3;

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
        long previous = 0;
        long pages = 0;
        long completed = 0;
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

        int readingDays = (int) days.values().stream().filter(count -> count > 0).count();
        var buckets = series.entrySet().stream()
                .map(entry -> new Bucket(entry.getKey(), entry.getValue()))
                .toList();
        return new Stats(pages, previous, pages - previous, readingDays, streakEndingOn(anchor, days),
                completed, buckets, topGenres(genres));
    }

    private static int streakEndingOn(LocalDate anchor, Map<LocalDate, Long> days) {
        int streak = 0;
        while (days.getOrDefault(anchor.minusDays(streak), 0L) > 0) {
            streak++;
        }
        return streak;
    }

    private static List<Genre> topGenres(Map<String, Long> genres) {
        var ranked = genres.entrySet().stream()
                .filter(entry -> entry.getValue() != 0)
                .map(entry -> new Genre(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(Genre::pages).reversed().thenComparing(Genre::name))
                .toList();
        if (ranked.size() <= TOP_GENRES) {
            return ranked;
        }

        var top = new ArrayList<>(ranked.subList(0, TOP_GENRES));
        long remaining = ranked.stream().skip(TOP_GENRES).mapToLong(Genre::pages).sum();
        top.add(new Genre("Outros", remaining));
        return List.copyOf(top);
    }
}
