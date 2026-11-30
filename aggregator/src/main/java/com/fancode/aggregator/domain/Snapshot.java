package com.fancode.aggregator.domain;

import java.time.Instant;

/**
 * A provider's full scoreboard at one point in its publication order. Not a delta.
 *
 * <p>Version is the tuple (sequence, revision), compared lexicographically. sourceTime is the provider's
 * own timestamp; it is informational and never decides which snapshot wins.
 */
public record Snapshot(
        long sequence,
        int revision,
        MatchStatus status,
        int innings,
        int runs,
        int wickets,
        String overs,
        Instant sourceTime) {
}
