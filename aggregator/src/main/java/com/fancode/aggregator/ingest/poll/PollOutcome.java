package com.fancode.aggregator.ingest.poll;

/**
 * Result of polling one match. Score and commentary are separate endpoints, so they succeed or fail independently.
 */
public record PollOutcome(String providerMatchId, Part score, Part commentary) {

    /**
     * @param ok      false if the fetch failed or the response was rejected; nothing was stored in that case
     * @param applied items stored (inserted or replaced)
     * @param ignored items that were equal to or older than what we already had
     * @param error   reason for the failure, or null
     */
    public record Part(boolean ok, int applied, int ignored, String error) {

        static Part ok(int applied, int ignored) {
            return new Part(true, applied, ignored, null);
        }

        static Part failed(String error) {
            return new Part(false, 0, 0, error);
        }
    }
}
