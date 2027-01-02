package com.vellumhub.engagement_service.share.config;

import com.vellumhub.engagement_service.EngagementServiceApplication;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import org.flywaydb.core.Flyway;
import java.time.Instant;
import com.vellumhub.engagement_service.module.reaction.domain.model.Reaction;
import java.time.OffsetDateTime;
import java.util.Map;
import com.vellumhub.engagement_service.module.rating.application.use_case.SaveReadingRatingUseCase;
import com.vellumhub.engagement_service.module.rating.domain.model.ReadingHistory;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.engagement_service.module.rating.domain.port.ReadingRatingRepository;
import com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary;
import com.vellumhub.engagement_service.module.reading_diary.infrastructure.ReadingDiaryStore;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.vellumhub.engagement_service.module.reaction.domain.port.ReactionRepository;
import com.vellumhub.engagement_service.module.reaction.domain.model.TypeReaction;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.awaitility.Awaitility.await;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@ActiveProfiles("prod")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FlywayPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("engagement_migration_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        runtimeProperties().forEach((name, value) -> registry.add(name, () -> value));
    }

    @Test
    @Order(1)
    void startsAgainstAnEmptyPostgresDatabaseAndAppliesAllMigrations(@Autowired JdbcTemplate jdbcTemplate) {
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where version in ('1', '2', '3', '4', '5') and success",
                Integer.class
        )).isEqualTo(5);
        assertThat(tableExists(jdbcTemplate, "book_snapshot")).isTrue();
        assertThat(tableExists(jdbcTemplate, "rating")).isTrue();
        assertThat(tableExists(jdbcTemplate, "reactions")).isTrue();
        assertThat(tableExists(jdbcTemplate, "reading_session_entries")).isTrue();
        assertThat(columnExists(jdbcTemplate, "reading_session_entries", "event_id")).isTrue();
        assertThat(columnIsNullable(jdbcTemplate, "reading_session_entries", "event_id")).isTrue();
        assertThat(indexExists(jdbcTemplate, "idx_reading_session_entries_event_id")).isTrue();
        assertThat(indexExists(jdbcTemplate, "idx_reading_session_entries_user_book_timestamp")).isTrue();
        assertThat(indexExists(jdbcTemplate, "idx_rating_user_id")).isTrue();
        assertThat(columnExists(jdbcTemplate, "reactions", "created_at")).isTrue();
        assertThat(columnExists(jdbcTemplate, "reactions", "updated_at")).isTrue();
        assertThat(columnIsNullable(jdbcTemplate, "reactions", "created_at")).isFalse();
        assertThat(columnIsNullable(jdbcTemplate, "reactions", "updated_at")).isFalse();
    }

    @Test
    @Order(6)
    void notesCanBeWrittenBeforeProgressProjectionAndPageTogetherWithIt(
            @Autowired ReadingDiaryStore store,
            @Autowired JdbcTemplate jdbc) {
        var owner = UUID.randomUUID();
        var outsider = UUID.randomUUID();
        var reading = UUID.randomUUID();
        var time = Instant.parse("2026-11-20T12:00:00Z");
        var note = new ReadingDiary.Note(
                UUID.randomUUID(),
                ReadingDiary.NoteType.QUOTE,
                10, "A private quotation", time);

        assertThat(store.create(owner, reading, note)).isEqualTo(note);
        assertThat(store.entries(outsider, reading, null, 10)).isEmpty();
        assertThat(store.update(outsider, reading, note)).isEmpty();
        assertThat(store.delete(outsider, reading, note.id())).isFalse();
        assertThat(store.entries(owner, reading, null, 10)).hasSize(1);

        jdbc.update("""
                INSERT INTO reading_session_entries (user_id, reading_session_id, page_read, type,
                    timestamp, read_at, page_delta) VALUES (?, ?, 10, 'READING', now(), ?, 8)
                """, owner, reading, time.atOffset(ZoneOffset.UTC));
        var newest = store.entries(owner, reading, null, 1).getFirst();
        assertThat(newest.delta()).isEqualTo(8);
        assertThat(newest.readAt()).isEqualTo(time);
        var cursor = new ReadingDiary.Cursor(
                newest.readAt(), newest.id());
        assertThat(store.entries(owner, reading, cursor, 10)).singleElement()
                .satisfies(entry -> assertThat(entry.text()).isEqualTo(note.text()));
        var updated = new ReadingDiary.Note(note.id(), ReadingDiary.NoteType.NOTE, null, "Edited note", null);
        assertThat(store.update(owner, reading, updated)).get()
                .satisfies(result -> {
                    assertThat(result.text()).isEqualTo("Edited note");
                    assertThat(result.readAt()).isEqualTo(time);
                    assertThat(result.page()).isNull();
                });
        var otherReading = UUID.randomUUID();
        store.create(owner, otherReading, new ReadingDiary.Note(UUID.randomUUID(), note.type(), note.page(), note.text(), time));
        store.purge(owner, reading);
        store.purge(owner, reading);
        assertThat(store.entries(owner, reading, null, 10)).isEmpty();
        assertThat(store.entries(owner, otherReading, null, 10)).hasSize(1);
        assertThatThrownBy(() -> store.create(owner, reading, note))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    @Order(7)
    void rereadingKeepsIndependentReviewsAndASingleOrderedRatingStream(
            @Autowired SaveReadingRatingUseCase save, @Autowired ReadingRatingRepository ratings,
            @Autowired ReadingDiaryStore diary, @Autowired JdbcTemplate jdbc) {
        var book = UUID.randomUUID();
        var user = UUID.randomUUID();
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var history = new ReadingHistory(java.util.List.of(second, first));
        jdbc.update("INSERT INTO book_snapshot(book_id) VALUES (?)",book);
        save.execute(user,book,first,history,new Review(3,"first"));
        save.execute(user,book,second,history,new Review(5,"second"));
        save.execute(user,book,first,history,new Review(2,"revised"));
        save.execute(user,book,second,history,new Review(5,"second"));
        assertThat(ratings.find(user,book,first)).contains(new Review(2,"revised"));
        assertThat(ratings.find(user,book,second)).contains(new Review(5,"second"));
        assertThat(ratings.find(UUID.randomUUID(),book,first)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT stars FROM rating WHERE user_id=? AND book_id=?",
                Integer.class,user,book)).isEqualTo(5);
        assertThat(jdbc.queryForList("""
                SELECT event_type FROM outbox_events WHERE aggregate_type='RATING' AND message_key=?
                ORDER BY aggregate_version
                """,String.class,user.toString())).containsExactly("RatingCreatedEvent","RatingUpdatedEvent");
        assertThatThrownBy(() -> save.execute(user,book,UUID.randomUUID(),history,new Review(5,"wrong")))
                .isInstanceOf(RatingNotFoundException.class);

        diary.purge(user, second);
        ratings.purge(user, second);
        ratings.purge(user, second);
        assertThat(ratings.find(user, book, second)).isEmpty();
        assertThat(ratings.find(user, book, first)).contains(new Review(2, "revised"));
        assertThatThrownBy(() -> save.execute(user, book, second, history, new Review(4, "late")))
                .isInstanceOf(RatingNotFoundException.class);
    }

    @Test
    @Order(8)
    void ratingUpgradePreservesUnlinkedLegacyReviews(@Autowired JdbcTemplate jdbc) {
        var migrations = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("rating_upgrade").defaultSchema("rating_upgrade");
        migrations.target("15").load().migrate();
        jdbc.update("INSERT INTO rating_upgrade.rating(user_id, book_id, stars, review) VALUES (?,?,4,'legacy')",
                UUID.randomUUID(),UUID.randomUUID());
        migrations.target("16").load().migrate();
        assertThat(jdbc.queryForObject("""
                SELECT review FROM rating_upgrade.rating WHERE stars=4 AND reading_id IS NULL
                """, String.class)).isEqualTo("legacy");
    }

    @Test
    @Order(99)
    void refusesToStartWhenTheMigratedSchemaBecomesIncompatible(@Autowired JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("alter table rating drop column stars");

        assertThatThrownBy(() -> startApplication())
                .hasStackTraceContaining("Schema");
    }

    @Test
    @Order(2)
    void concurrentReactionUpdatesReadTheLastCommittedType(
            @Autowired JdbcTemplate jdbc,
            @Autowired ReactionRepository reactions,
            @Autowired PlatformTransactionManager transactionManager
    ) throws Exception {
        UUID owner = UUID.randomUUID();
        long reactionId = -292L;
        jdbc.update("insert into reactions (id, user_id, type_reaction, created_at, updated_at) "
                + "values (?, ?, 'POSITIVE', current_timestamp, current_timestamp)", reactionId, owner);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> transaction.execute(status -> {
                var reaction = reactions.findByIdForUpdate(reactionId).orElseThrow();
                locked.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release reaction lock");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                TypeReaction previous = reaction.updateType(TypeReaction.VERY_POSITIVE, owner);
                reactions.save(reaction);
                return previous;
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> transaction.execute(status -> {
                var reaction = reactions.findByIdForUpdate(reactionId).orElseThrow();
                TypeReaction previous = reaction.updateType(TypeReaction.NEGATIVE, owner);
                reactions.save(reaction);
                return previous;
            }));
            // Observe a real PostgreSQL lock wait, rather than relying on thread timing.
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(jdbc.queryForObject("select count(*) from pg_stat_activity "
                            + "where datname = current_database() and wait_event_type = 'Lock' "
                            + "and query like '%reactions%'", Integer.class)).isPositive());
            assertThat(second.isDone()).isFalse();
            release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(TypeReaction.POSITIVE);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(TypeReaction.VERY_POSITIVE);
            assertThat(reactions.findById(reactionId).orElseThrow().getTypeReaction())
                    .isEqualTo(TypeReaction.NEGATIVE);
        } finally {
            release.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            jdbc.update("delete from reactions where id = ?", reactionId);
        }
    }

    @Test
    @Order(3)
    void upgradesExistingReactionsAndAcceptsLegacyInserts(@Autowired JdbcTemplate jdbc) {
        String schema = "reaction_upgrade";
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).target("2").load().migrate();
        UUID owner = UUID.randomUUID();
        jdbc.update("insert into reaction_upgrade.reactions (id, user_id, type_reaction) "
                + "values (1, ?, 'POSITIVE')", owner);

        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).load().migrate();

        Map<String, Object> migrated = jdbc.queryForMap(
                "select type_reaction, created_at, updated_at from reaction_upgrade.reactions where id = 1");
        assertThat(migrated.get("type_reaction")).isEqualTo("POSITIVE");
        assertThat(migrated.get("created_at")).isNotNull().isEqualTo(migrated.get("updated_at"));
        // Old binaries omit the new columns; these inserts must survive the rollout.
        jdbc.update("insert into reaction_upgrade.reactions (id, user_id, type_reaction) "
                + "values (2, ?, 'NEGATIVE')", owner);
        assertThat(jdbc.queryForObject("select created_at = updated_at from reaction_upgrade.reactions "
                + "where id = 2", Boolean.class)).isTrue();

        OffsetDateTime occurrence = OffsetDateTime.parse("2026-09-19T12:00:00.123456Z");
        jdbc.update("insert into reaction_upgrade.reactions "
                + "(id, user_id, type_reaction, created_at, updated_at) values (3, ?, 'POSITIVE', ?, ?)",
                owner, occurrence, occurrence);
        assertThat(jdbc.queryForObject("select created_at from reaction_upgrade.reactions where id = 3",
                OffsetDateTime.class)).isEqualTo(occurrence);
    }

    @Test
    @Order(4)
    void occurrenceMetadataSurvivesJpaRoundTrips(
            @Autowired ReactionRepository reactions,
            @Autowired PlatformTransactionManager transactionManager
    ) {
        UUID owner = UUID.randomUUID();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Reaction saved = transaction.execute(status -> reactions.save(Reaction.of(owner, null,
                TypeReaction.POSITIVE, Instant.parse("2026-09-19T12:00:00.123456789Z"))));
        assertThat(saved).isNotNull();
        Reaction loaded = reactions.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(loaded.getUpdatedAt()).isEqualTo(saved.getUpdatedAt());

        Reaction updated = transaction.execute(status -> {
            Reaction reaction = reactions.findByIdForUpdate(saved.getId()).orElseThrow();
            reaction.updateType(TypeReaction.NEGATIVE, owner, Instant.parse("2026-09-19T12:01:00.987654999Z"));
            return reactions.save(reaction);
        });
        assertThat(updated).isNotNull();
        Reaction reloaded = reactions.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(reloaded.getUpdatedAt()).isEqualTo(updated.getUpdatedAt());
        assertThat(reloaded.getTypeReaction()).isEqualTo(TypeReaction.NEGATIVE);
    }

    private static ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(EngagementServiceApplication.class)
                .profiles("prod")
                .web(WebApplicationType.SERVLET)
                .properties(startupProperties())
                .run();
    }

    private static Map<String, Object> startupProperties() {
        return Map.of(
                "SPRING_DATASOURCE_URL", POSTGRES.getJdbcUrl(),
                "SPRING_DATASOURCE_USERNAME", POSTGRES.getUsername(),
                "SPRING_DATASOURCE_PASSWORD", POSTGRES.getPassword(),
                "KAFKA_BOOTSTRAP_SERVERS", "localhost:65535",
                "JWT_PUBLIC_KEY_LOCATION", "classpath:security/test-public.pem");
    }

    private static Map<String, Object> runtimeProperties() {
        return Map.of(
                "spring.datasource.url", POSTGRES.getJdbcUrl(),
                "spring.datasource.username", POSTGRES.getUsername(),
                "spring.datasource.password", POSTGRES.getPassword(),
                "spring.kafka.bootstrap-servers", "localhost:65535",
                "spring.kafka.listener.auto-startup", "false",
                "spring.kafka.admin.fail-fast", "false",
                "management.health.kafka.enabled", "false",
                "jwt.public-key-location", "classpath:security/test-public.pem",
                "server.port", "0");
    }

    private boolean tableExists(JdbcTemplate jdbcTemplate, String table) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from information_schema.tables where table_schema = 'public' and table_name = ?)",
                Boolean.class,
                table
        ));
    }

    private boolean indexExists(JdbcTemplate jdbcTemplate, String index) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from pg_indexes where schemaname = 'public' and indexname = ?)",
                Boolean.class,
                index
        ));
    }

    private boolean columnExists(JdbcTemplate jdbcTemplate, String table, String column) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select exists (select 1 from information_schema.columns where table_schema = 'public' and table_name = ? and column_name = ?)",
                Boolean.class,
                table,
                column
        ));
    }

    private boolean columnIsNullable(JdbcTemplate jdbcTemplate, String table, String column) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select is_nullable = 'YES' from information_schema.columns where table_schema = 'public' and table_name = ? and column_name = ?",
                Boolean.class,
                table,
                column
        ));
    }
    @Test
    @Order(5)
    void subjectOwnershipIsEnforcedAgainstRealPostgres(
            @Autowired JdbcTemplate jdbc,
            @Autowired com.vellumhub.engagement_service.module.reaction.application.use_case.GetReactionUseCase getReaction,
            @Autowired com.vellumhub.engagement_service.module.reaction.application.use_case.UpdateReactionUseCase updateReaction,
            @Autowired com.vellumhub.engagement_service.module.rating.domain.use_case.GetUserRatingUseCase getRatings,
            @Autowired com.vellumhub.engagement_service.module.rating.domain.use_case.UpdateRatingUseCase updateRating
    ) {
        UUID owner = UUID.randomUUID(), intruder = UUID.randomUUID(), book = UUID.randomUUID();
        long reactionId = -313131L;
        jdbc.update("INSERT INTO reactions(id,user_id,type_reaction,created_at,updated_at) "
                + "VALUES (?,?, 'POSITIVE', now(), now())", reactionId, owner);
        long ratingId = jdbc.queryForObject("INSERT INTO rating(user_id,book_id,stars,review,timestamp) "
                + "VALUES (?,?,4,'Original review',now()) RETURNING id", Long.class, owner, book);
        try {
            assertThatThrownBy(() -> getReaction.execute(
                    com.vellumhub.engagement_service.module.reaction.application.query.GetReactionQuery.of(reactionId, intruder)))
                    .isInstanceOf(com.vellumhub.engagement_service.module.reaction.domain.exception.ReactionNotFoundException.class);
            assertThat(getReaction.execute(
                    com.vellumhub.engagement_service.module.reaction.application.query.GetReactionQuery.of(reactionId, owner))
                    .getUserId()).isEqualTo(owner);

            assertThatThrownBy(() -> updateReaction.execute(
                    com.vellumhub.engagement_service.module.reaction.application.command.UpdateReactionCommand.of(
                            intruder, reactionId, TypeReaction.NEGATIVE)))
                    .isInstanceOf(com.vellumhub.engagement_service.module.reaction.domain.exception.ReactionNotFoundException.class);
            assertThat(jdbc.queryForObject("SELECT type_reaction FROM reactions WHERE id=?", String.class, reactionId))
                    .isEqualTo("POSITIVE");

            assertThatThrownBy(() -> getRatings.execute(
                    new com.vellumhub.engagement_service.module.rating.domain.command.GetUserRatingCommand(
                            owner, intruder, null, null, null, null, 0, 10)))
                    .isInstanceOf(com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException.class);
            assertThat(getRatings.execute(
                    new com.vellumhub.engagement_service.module.rating.domain.command.GetUserRatingCommand(
                            owner, owner, null, null, null, null, 0, 10)).getContent())
                    .anyMatch(r -> r.getId().equals(ratingId));

            assertThatThrownBy(() -> updateRating.execute(
                    new com.vellumhub.engagement_service.module.rating.domain.command.UpdateRatingCommand(
                            ratingId, 1, "Tampered"), intruder))
                    .isInstanceOf(com.vellumhub.engagement_service.module.rating.domain.exception.RatingNotFoundException.class);
            assertThat(jdbc.queryForObject("SELECT review FROM rating WHERE id=?", String.class, ratingId))
                    .isEqualTo("Original review");
        } finally {
            jdbc.update("DELETE FROM rating WHERE id=?", ratingId);
            jdbc.update("DELETE FROM reactions WHERE id=?", reactionId);
        }
    }

}
