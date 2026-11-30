package com.fancode.aggregator.domain;

import java.time.Instant;

/**
 * One logical ball of commentary. Identity is ballId (per provider); a higher revision replaces the stored item.
 * sequence is the display order. over/ball are descriptive only and never validated.
 */
public record Ball(
        String ballId,
        long sequence,
        int revision,
        int innings,
        int over,
        int ball,
        String text,
        Instant sourceTime) {
}
