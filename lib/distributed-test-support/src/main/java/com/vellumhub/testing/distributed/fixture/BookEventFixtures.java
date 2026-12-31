package com.vellumhub.testing.distributed.fixture;

import com.vellumhub.kafka.contracts.book.BookChangedEvent;

import java.util.List;
import java.util.UUID;

public final class BookEventFixtures {

    private BookEventFixtures() {
    }

    public static BookChangedEvent createdBook(UUID bookId) {
        return new BookChangedEvent(
                UUID.randomUUID(), java.time.Instant.now(), bookId, 0, BookChangedEvent.Kind.CREATED,
                new BookChangedEvent.State(
                "Distributed Systems in Practice",
                "A deterministic distributed-test fixture",
                2026,
                "https://example.test/covers/distributed-systems.jpg",
                "VellumHub", "9780000000000", 300, "Fixture",
                List.of("distributed-systems", "testing"))
        );
    }
}
