package com.fancode.aggregator.api;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.MatchStatus;

import java.time.Instant;
import java.util.List;

/** Client-facing response bodies. */
public final class ApiViews {

    private ApiViews() {
    }

    public record ScoreSummary(int innings, int runs, int wickets, String overs) {
    }

    /**
     * Used by GET /matches (one per match) and GET /matches/{id}. score and status are null until a snapshot exists.
     *
     * @param source       provider the view comes from, or null if no provider has sent anything yet
     * @param providerTime the provider's own timestamp for the snapshot (informational)
     * @param updatedAt    when the aggregator stored the snapshot
     */
    public record MatchView(String matchId, String name, MatchStatus status, ScoreSummary score, String source,
                            Instant providerTime, Instant updatedAt) {
    }

    /** GET /matches/{id}/score. All score fields are null until a snapshot exists. */
    public record ScoreView(String matchId, MatchStatus status, Integer innings, Integer runs, Integer wickets,
                            String overs, String source, Instant providerTime, Instant updatedAt) {
    }

    public record CommentaryItem(String ballId, long sequence, int revision, int innings, int over, int ball,
                                 String text, Instant occurredAt) {

        static CommentaryItem from(Ball b) {
            return new CommentaryItem(b.ballId(), b.sequence(), b.revision(), b.innings(), b.over(), b.ball(),
                    b.text(), b.sourceTime());
        }
    }

    /** GET /matches/{id}/commentary. One item per logical ball, in sequence order. */
    public record CommentaryView(String matchId, String source, List<CommentaryItem> items) {
    }
}
