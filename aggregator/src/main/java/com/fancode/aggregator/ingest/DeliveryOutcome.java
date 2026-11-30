package com.fancode.aggregator.ingest;

import com.fancode.aggregator.domain.ApplyOutcome;

/** Result of processing one pushed delivery. */
public record DeliveryOutcome(boolean duplicate, ApplyOutcome snapshot, ApplyOutcome commentary) {

    public static DeliveryOutcome ofDuplicate() {
        return new DeliveryOutcome(true, ApplyOutcome.IGNORED, ApplyOutcome.IGNORED);
    }
}
