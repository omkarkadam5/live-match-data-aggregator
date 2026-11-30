package com.fancode.aggregator.ingest.push;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.MatchStatus;
import com.fancode.aggregator.domain.Snapshot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;

/**
 * Provider A webhook payload, exactly as the provider sends it. Converted to the internal model before ingestion.
 * snapshot and commentary are each optional, but when present all their fields are required.
 */
public record ProviderAEvent(
        @NotBlank String provider,
        @NotBlank String deliveryId,
        Instant occurredAt,
        @NotBlank String providerMatchId,
        @Valid SnapshotPayload snapshot,
        @Valid CommentaryPayload commentary) {

    public record SnapshotPayload(
            @NotNull @PositiveOrZero Long sequence,
            @NotNull @Min(1) Integer revision,
            @NotNull MatchStatus status,
            @NotNull @Min(1) Integer innings,
            @NotNull @PositiveOrZero Integer runs,
            @NotNull @PositiveOrZero Integer wickets,
            @NotBlank String overs) {

        Snapshot toDomain(Instant occurredAt) {
            return new Snapshot(sequence, revision, status, innings, runs, wickets, overs, occurredAt);
        }
    }

    public record CommentaryPayload(
            @NotBlank String ballId,
            @NotNull @PositiveOrZero Long sequence,
            @NotNull @Min(1) Integer revision,
            @NotNull @Min(1) Integer innings,
            @NotNull @PositiveOrZero Integer over,
            @NotNull @PositiveOrZero Integer ball,
            @NotNull String text) {

        Ball toDomain(Instant occurredAt) {
            return new Ball(ballId, sequence, revision, innings, over, ball, text, occurredAt);
        }
    }
}
