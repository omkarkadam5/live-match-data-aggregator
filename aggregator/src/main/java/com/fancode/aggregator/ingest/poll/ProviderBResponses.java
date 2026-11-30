package com.fancode.aggregator.ingest.poll;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.MatchStatus;
import com.fancode.aggregator.domain.Snapshot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;
import java.util.List;

/** Provider B response bodies, exactly as the provider sends them. */
public final class ProviderBResponses {

    private ProviderBResponses() {
    }

    public record ScoreResponse(
            @NotBlank String provider,
            @NotBlank String providerMatchId,
            @NotNull @Valid SnapshotBody snapshot) {
    }

    public record SnapshotBody(
            @NotNull @PositiveOrZero Long sequence,
            @NotNull @Min(1) Integer revision,
            @NotNull MatchStatus status,
            @NotNull @Min(1) Integer innings,
            @NotNull @PositiveOrZero Integer runs,
            @NotNull @PositiveOrZero Integer wickets,
            @NotBlank String overs,
            Instant asOf) {

        public Snapshot toDomain() {
            return new Snapshot(sequence, revision, status, innings, runs, wickets, overs, asOf);
        }
    }

    public record CommentaryResponse(
            @NotBlank String provider,
            @NotBlank String providerMatchId,
            @NotNull List<@NotNull @Valid CommentaryItem> items) {
    }

    public record CommentaryItem(
            @NotBlank String ballId,
            @NotNull @PositiveOrZero Long sequence,
            @NotNull @Min(1) Integer revision,
            @NotNull @Min(1) Integer innings,
            @NotNull @PositiveOrZero Integer over,
            @NotNull @PositiveOrZero Integer ball,
            @NotNull String text,
            Instant occurredAt) {

        public Ball toDomain() {
            return new Ball(ballId, sequence, revision, innings, over, ball, text, occurredAt);
        }
    }
}
