package com.fancode.aggregator.ingest.push;

import com.fancode.aggregator.ingest.DeliveryOutcome;

/**
 * Body of a 200 webhook response. The 200 itself is the acknowledgement: the delivery is durably processed
 * (or was already processed earlier) and must not be retried. The fields are for debugging only.
 *
 * @param result     "processed" or "duplicate"
 * @param snapshot   "applied", "ignored" (stale or equal tuple) or "absent"
 * @param commentary "applied", "ignored" (equal or lower revision) or "absent"
 */
public record WebhookResponse(String deliveryId, String result, String snapshot, String commentary) {

    static WebhookResponse from(String deliveryId, DeliveryOutcome outcome) {
        return new WebhookResponse(
                deliveryId,
                outcome.duplicate() ? "duplicate" : "processed",
                outcome.snapshot().name().toLowerCase(),
                outcome.commentary().name().toLowerCase());
    }
}
