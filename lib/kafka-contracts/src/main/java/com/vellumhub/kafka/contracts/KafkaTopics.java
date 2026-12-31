package com.vellumhub.kafka.contracts;

public final class KafkaTopics {


    /** Ordered, full-snapshot Book lifecycle stream (v2). */
    public static final String BOOK_EVENTS = "book-events";

    /** Bounded-context streams contain immutable facts, not commands. */
    public static final String ENGAGEMENT_RATINGS = "engagement.ratings.v1";
    public static final String ENGAGEMENT_REACTIONS = "engagement.reactions.v1";


    public static final String USER_PREFERENCE_EVENTS = "user-preference-events";


    public static final String READING_PROGRESS = "reading-progress-events";
    public static final String DLT_PATTERN = ".*-dlt";
    public static final String DLT_SUFFIX = "-dlt";

    private KafkaTopics() {
    }
}
