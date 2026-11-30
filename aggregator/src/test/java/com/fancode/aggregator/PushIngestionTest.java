package com.fancode.aggregator;

import org.junit.jupiter.api.Test;

import static com.fancode.aggregator.ProviderAEvents.ball;
import static com.fancode.aggregator.ProviderAEvents.event;
import static com.fancode.aggregator.ProviderAEvents.snapshot;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PushIngestionTest extends AggregatorTestSupport {

    @Test
    void orderedIngestion() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("processed"))
                .andExpect(jsonPath("$.snapshot").value("applied"))
                .andExpect(jsonPath("$.commentary").value("applied"));
        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")))
                .andExpect(status().isOk());

        getScore()
                .andExpect(jsonPath("$.status").value("live"))
                .andExpect(jsonPath("$.innings").value(1))
                .andExpect(jsonPath("$.runs").value(4))
                .andExpect(jsonPath("$.wickets").value(1))
                .andExpect(jsonPath("$.overs").value("0.5"))
                .andExpect(jsonPath("$.source").value("provider-a"));
        getCommentary()
                .andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2")))
                .andExpect(jsonPath("$.items[*].text").value(contains("four", "out")));
    }

    @Test
    void duplicateDeliveryLeavesStateUnchanged() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));

        // Exact retry.
        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("duplicate"));

        // Same deliveryId with different content: still the same message, so it is not processed again,
        // even though its tuple and revision would otherwise win.
        push(event("d2", snapshot(9, 1, 99, 9, "9.9"), ball("b2", 2, 5, "tampered")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("duplicate"));

        getScore()
                .andExpect(jsonPath("$.runs").value(4))
                .andExpect(jsonPath("$.wickets").value(1))
                .andExpect(jsonPath("$.overs").value("0.5"));
        getCommentary()
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[1].text").value("out"))
                .andExpect(jsonPath("$.items[1].revision").value(1));
    }

    @Test
    void olderSnapshotAfterNewerKeepsNewerScoreAndStillStoresLateBallInSequenceOrder() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));
        push(event("d4", snapshot(4, 1, 10, 1, "1.1"), ball("b4", 4, 1, "six")));

        // A gap in commentary does not hold back the newer score.
        getScore().andExpect(jsonPath("$.runs").value(10));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b4")));

        // d3 arrives late: its snapshot (3,1) is older than the stored (4,1), but its ball is new.
        push(event("d3", snapshot(3, 1, 8, 1, "1.0"), ball("b3", 3, 1, "two")))
                .andExpect(jsonPath("$.result").value("processed"))
                .andExpect(jsonPath("$.snapshot").value("ignored"))
                .andExpect(jsonPath("$.commentary").value("applied"));

        getScore()
                .andExpect(jsonPath("$.runs").value(10))
                .andExpect(jsonPath("$.wickets").value(1))
                .andExpect(jsonPath("$.overs").value("1.1"));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b3", "b4")));
    }

    @Test
    void commentaryCorrectionReplacesTextAndKeepsOneEntryPerBall() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));

        // Correction: new deliveryId, same ballId, higher revision. Sent without a snapshot.
        push(event("d5", null, ball("b2", 2, 2, "out, review stays out")))
                .andExpect(jsonPath("$.snapshot").value("absent"))
                .andExpect(jsonPath("$.commentary").value("applied"));

        getCommentary()
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[1].ballId").value("b2"))
                .andExpect(jsonPath("$.items[1].revision").value(2))
                .andExpect(jsonPath("$.items[1].text").value("out, review stays out"));

        // A late copy of the older revision does not undo the correction.
        push(event("d6", null, ball("b2", 2, 1, "out")))
                .andExpect(jsonPath("$.commentary").value("ignored"));
        getCommentary().andExpect(jsonPath("$.items[1].text").value("out, review stays out"));
    }

    @Test
    void snapshotCorrectionWithHigherRevisionIsAppliedButEqualTupleIsNot() throws Exception {
        push(event("d1", snapshot(4, 1, 10, 1, "1.1"), null));

        push(event("d2", snapshot(4, 1, 99, 9, "9.9"), null))
                .andExpect(jsonPath("$.snapshot").value("ignored"));
        getScore().andExpect(jsonPath("$.runs").value(10));

        push(event("d3", snapshot(4, 2, 11, 1, "1.1"), null))
                .andExpect(jsonPath("$.snapshot").value("applied"));
        getScore().andExpect(jsonPath("$.runs").value(11));

        // (5,1) is newer than (4,9): sequence is compared first.
        push(event("d4", snapshot(4, 9, 12, 1, "1.1"), null));
        push(event("d5", snapshot(5, 1, 14, 1, "1.2"), null))
                .andExpect(jsonPath("$.snapshot").value("applied"));
        getScore().andExpect(jsonPath("$.runs").value(14));
    }

    @Test
    void statusOnlyUpdateChangesStatus() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
        push(event("d2", snapshot(2, 1, "innings_break", 4, 0, "0.4"), null))
                .andExpect(jsonPath("$.commentary").value("absent"));

        getScore().andExpect(jsonPath("$.status").value("innings_break"));
    }

    /** The full table from the assignment's "Worked push example", step by step. */
    @Test
    void readmeWorkedExample() throws Exception {
        push(event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
        getScore().andExpect(jsonPath("$.runs").value(4)).andExpect(jsonPath("$.wickets").value(0));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1")));

        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));
        getScore().andExpect(jsonPath("$.runs").value(4)).andExpect(jsonPath("$.wickets").value(1));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2")));

        push(event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));
        getScore().andExpect(jsonPath("$.runs").value(4)).andExpect(jsonPath("$.wickets").value(1));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2")));

        push(event("d4", snapshot(4, 1, 10, 1, "1.1"), ball("b4", 4, 1, "b4")));
        getScore().andExpect(jsonPath("$.runs").value(10)).andExpect(jsonPath("$.wickets").value(1));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b4")));

        push(event("d3", snapshot(3, 1, 8, 1, "1.0"), ball("b3", 3, 1, "b3")));
        getScore().andExpect(jsonPath("$.runs").value(10)).andExpect(jsonPath("$.wickets").value(1));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b3", "b4")));

        push(event("d5", snapshot(4, 1, 10, 1, "1.1"), ball("b2", 2, 2, "out, review stays out")));
        getScore().andExpect(jsonPath("$.runs").value(10)).andExpect(jsonPath("$.wickets").value(1));
        getCommentary()
                .andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b3", "b4")))
                .andExpect(jsonPath("$.items[1].text").value("out, review stays out"));
    }

    @Test
    void rejectsMalformedPayloadsWithoutStoringAnything() throws Exception {
        // Invalid status value.
        push(event("bad-1", snapshot(1, 1, "weird", 4, 0, "0.4"), null)).andExpect(status().isBadRequest());
        // Missing deliveryId.
        push("{\"provider\":\"provider-a\",\"providerMatchId\":\"a-match-1001\"}").andExpect(status().isBadRequest());
        // Snapshot present but incomplete.
        push(event("bad-2", "{\"sequence\":1}", null)).andExpect(status().isBadRequest());
        // Wrong provider on the Provider A endpoint.
        push(event("bad-3", null, null).replace("provider-a", "provider-b")).andExpect(status().isBadRequest());
        // Unknown provider match id.
        push(event("bad-4", snapshot(1, 1, 4, 0, "0.4"), null).replace("a-match-1001", "a-match-9999"))
                .andExpect(status().isUnprocessableContent());

        getScore().andExpect(jsonPath("$.runs").doesNotExist());
        // A rejected delivery is not recorded, so a valid retry with the same id is processed.
        push(event("bad-4", snapshot(1, 1, 4, 0, "0.4"), null)).andExpect(jsonPath("$.result").value("processed"));
    }
}
