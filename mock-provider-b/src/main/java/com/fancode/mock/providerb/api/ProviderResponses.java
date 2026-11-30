package com.fancode.mock.providerb.api;

import java.time.Instant;
import java.util.List;

/** Response bodies in Provider B's wire format. */
public final class ProviderResponses {

    public static final String PROVIDER = "provider-b";

    private ProviderResponses() {
    }

    public record ScoreResponse(String provider, String providerMatchId, SnapshotBody snapshot) {
    }

    public record SnapshotBody(long sequence, int revision, String status, int innings, int runs, int wickets,
                               String overs, Instant asOf) {

        public SnapshotBody withAsOf(Instant newAsOf) {
            return new SnapshotBody(sequence, revision, status, innings, runs, wickets, overs, newAsOf);
        }
    }

    public record CommentaryResponse(String provider, String providerMatchId, List<CommentaryItem> items) {
    }

    public record CommentaryItem(String ballId, long sequence, int revision, int innings, int over, int ball,
                                 String text, Instant occurredAt) {
    }
}
