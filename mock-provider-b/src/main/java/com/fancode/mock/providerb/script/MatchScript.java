package com.fancode.mock.providerb.script;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

/** The scripted match, as written in match-script.json. */
public record MatchScript(String providerMatchId, Instant startTime, int stepSpacingSeconds, List<Step> steps) {

    public enum StepType {
        /** Publish a new state: optionally replace the snapshot, and add or correct balls. */
        @JsonProperty("publish")
        PUBLISH,
        /** Serve exactly the previous response again. */
        @JsonProperty("unchanged")
        UNCHANGED,
        /** Serve the state of an earlier step (staleOfStep), but with the current step's asOf timestamp. */
        @JsonProperty("stale")
        STALE,
        /** Fail both endpoints with httpStatus (default 503). */
        @JsonProperty("error")
        ERROR
    }

    public record Step(String name, StepType type, SnapshotDef snapshot, List<BallDef> balls,
                       Integer staleOfStep, Integer httpStatus) {
    }

    public record SnapshotDef(long sequence, int revision, String status, int innings, int runs, int wickets,
                              String overs) {
    }

    public record BallDef(String ballId, long sequence, int revision, int innings, int over, int ball, String text) {
    }
}
