package com.fancode.mock.providerb.script;

import com.fancode.mock.providerb.api.ProviderResponses.CommentaryItem;
import com.fancode.mock.providerb.api.ProviderResponses.CommentaryResponse;
import com.fancode.mock.providerb.api.ProviderResponses.ScoreResponse;
import com.fancode.mock.providerb.api.ProviderResponses.SnapshotBody;
import com.fancode.mock.providerb.script.MatchScript.BallDef;
import com.fancode.mock.providerb.script.MatchScript.SnapshotDef;
import com.fancode.mock.providerb.script.MatchScript.Step;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.fancode.mock.providerb.api.ProviderResponses.PROVIDER;

/**
 * Precomputes the exact response served at every step of a {@link MatchScript}.
 * Because every response is computed up front from the script, the mock is fully deterministic.
 */
public final class MatchTimeline {

    /** What both endpoints return while the mock is at one step. */
    public sealed interface StepResponse permits Ok, Failure {
        String name();
    }

    public record Ok(String name, ScoreResponse score, CommentaryResponse commentary) implements StepResponse {
    }

    public record Failure(String name, int httpStatus) implements StepResponse {
    }

    private final String providerMatchId;
    private final List<StepResponse> responses;

    private MatchTimeline(String providerMatchId, List<StepResponse> responses) {
        this.providerMatchId = providerMatchId;
        this.responses = List.copyOf(responses);
    }

    public String providerMatchId() {
        return providerMatchId;
    }

    public int size() {
        return responses.size();
    }

    public StepResponse at(int step) {
        return responses.get(step);
    }

    public static MatchTimeline from(MatchScript script) {
        List<StepResponse> responses = new ArrayList<>();
        SnapshotBody snapshot = null;
        Map<String, CommentaryItem> balls = new LinkedHashMap<>();
        Ok lastOk = null;

        for (int i = 0; i < script.steps().size(); i++) {
            Step step = script.steps().get(i);
            Instant stepTime = script.startTime().plusSeconds((long) i * script.stepSpacingSeconds());

            StepResponse response = switch (step.type()) {
                case PUBLISH -> {
                    if (step.snapshot() != null) {
                        snapshot = toBody(step.snapshot(), stepTime);
                    }
                    if (step.balls() != null) {
                        for (BallDef b : step.balls()) {
                            balls.put(b.ballId(), toItem(b, stepTime));
                        }
                    }
                    if (snapshot == null) {
                        throw new IllegalStateException("Step " + i + " publishes before any snapshot exists");
                    }
                    yield ok(script.providerMatchId(), step.name(), snapshot, balls);
                }
                case UNCHANGED -> {
                    requirePrevious(lastOk, i);
                    yield new Ok(step.name(), lastOk.score(), lastOk.commentary());
                }
                case STALE -> {
                    if (step.staleOfStep() == null || step.staleOfStep() >= i
                            || !(responses.get(step.staleOfStep()) instanceof Ok old)) {
                        throw new IllegalStateException("Step " + i + " must point staleOfStep at an earlier OK step");
                    }
                    ScoreResponse staleScore = new ScoreResponse(PROVIDER, script.providerMatchId(),
                            old.score().snapshot().withAsOf(stepTime));
                    yield new Ok(step.name(), staleScore, old.commentary());
                }
                case ERROR -> new Failure(step.name(), step.httpStatus() == null ? 503 : step.httpStatus());
            };

            responses.add(response);
            if (response instanceof Ok ok && step.type() != MatchScript.StepType.STALE) {
                lastOk = ok;
            }
        }
        return new MatchTimeline(script.providerMatchId(), responses);
    }

    private static void requirePrevious(Ok lastOk, int step) {
        if (lastOk == null) {
            throw new IllegalStateException("Step " + step + " repeats a response but none was published yet");
        }
    }

    private static Ok ok(String providerMatchId, String name, SnapshotBody snapshot, Map<String, CommentaryItem> balls) {
        List<CommentaryItem> items = balls.values().stream()
                .sorted(Comparator.comparingLong(CommentaryItem::sequence))
                .toList();
        return new Ok(name,
                new ScoreResponse(PROVIDER, providerMatchId, snapshot),
                new CommentaryResponse(PROVIDER, providerMatchId, items));
    }

    private static SnapshotBody toBody(SnapshotDef s, Instant asOf) {
        return new SnapshotBody(s.sequence(), s.revision(), s.status(), s.innings(), s.runs(), s.wickets(),
                s.overs(), asOf);
    }

    private static CommentaryItem toItem(BallDef b, Instant occurredAt) {
        return new CommentaryItem(b.ballId(), b.sequence(), b.revision(), b.innings(), b.over(), b.ball(),
                b.text(), occurredAt);
    }
}
