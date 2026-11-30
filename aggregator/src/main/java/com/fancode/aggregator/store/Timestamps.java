package com.fancode.aggregator.store;

import java.time.Instant;

/** Timestamps are stored as ISO-8601 text in SQLite. */
final class Timestamps {

    private Timestamps() {
    }

    static String toDb(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    static Instant fromDb(String value) {
        return value == null ? null : Instant.parse(value);
    }
}
