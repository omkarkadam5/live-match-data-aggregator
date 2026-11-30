package com.fancode.aggregator;

import com.fancode.aggregator.ingest.poll.PollOutcome;
import com.fancode.aggregator.ingest.poll.ProviderBPoller;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.fancode.aggregator.FakeProviderB.commentary;
import static com.fancode.aggregator.FakeProviderB.item;
import static com.fancode.aggregator.FakeProviderB.score;
import static com.fancode.aggregator.ProviderAEvents.ball;
import static com.fancode.aggregator.ProviderAEvents.event;
import static com.fancode.aggregator.ProviderAEvents.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PollIngestionTest extends AggregatorTestSupport {

    static final FakeProviderB providerB = new FakeProviderB();

    @DynamicPropertySource
    static void providerB(DynamicPropertyRegistry registry) {
        registry.add("aggregator.provider-b.base-url", providerB::baseUrl);
    }

    @AfterAll
    static void stopProviderB() {
        providerB.close();
    }

    @Autowired
    ProviderBPoller poller;

    private PollOutcome poll() {
        return poller.pollMatch(FakeProviderB.MATCH);
    }

    @Test
    void repeatedIdenticalPollsDoNotDuplicateBalls() throws Exception {
        providerB.serveScore(score(15, 1, 98, 2, "12.4", "2026-10-22T14:03:11Z"));
        providerB.serveCommentary(commentary(item("inn1-12.3", 75, 1, "dot"), item("inn1-12.4", 76, 1, "four")));

        PollOutcome first = poll();
        assertThat(first.score().applied()).isEqualTo(1);
        assertThat(first.commentary().applied()).isEqualTo(2);

        for (int i = 0; i < 3; i++) {
            PollOutcome again = poll();
            assertThat(again.score()).isEqualTo(new PollOutcome.Part(true, 0, 1, null));
            assertThat(again.commentary()).isEqualTo(new PollOutcome.Part(true, 0, 2, null));
        }

        getScore()
                .andExpect(jsonPath("$.runs").value(98))
                .andExpect(jsonPath("$.overs").value("12.4"))
                .andExpect(jsonPath("$.source").value("provider-b"));
        getCommentary()
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[*].ballId").value(contains("inn1-12.3", "inn1-12.4")));
    }

    @Test
    void stalePollWithRecentTimestampLosesToNewerStoredTuple() throws Exception {
        providerB.serveScore(score(15, 1, 98, 2, "12.4", "2026-10-22T14:03:11Z"));
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot"), item("b2", 76, 1, "four")));
        poll();

        // A stale replica: older tuple (14, 3), newer asOf, and a commentary list missing the latest ball.
        providerB.serveScore(score(14, 3, 94, 2, "12.3", "2026-10-22T14:09:59Z"));
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot")));

        PollOutcome stale = poll();
        assertThat(stale.score().ok()).isTrue();
        assertThat(stale.score().applied()).isZero();

        getScore()
                .andExpect(jsonPath("$.runs").value(98))
                .andExpect(jsonPath("$.overs").value("12.4"))
                .andExpect(jsonPath("$.providerTime").value("2026-10-22T14:03:11Z"));
        getCommentary().andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2")));
    }

    @Test
    void providerErrorLeavesLastGoodStateInPlace() throws Exception {
        providerB.serveScore(score(15, 1, 98, 2, "12.4", "2026-10-22T14:03:11Z"));
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot")));
        poll();

        providerB.failScore(503);
        providerB.failCommentary(503);
        PollOutcome failed = poll();
        assertThat(failed.score()).isEqualTo(new PollOutcome.Part(false, 0, 0, "HTTP 503"));
        assertThat(failed.commentary().ok()).isFalse();

        getScore().andExpect(status().isOk())
                .andExpect(jsonPath("$.runs").value(98))
                .andExpect(jsonPath("$.status").value("live"));
        getCommentary().andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)));

        // Recovery: the next good response is applied as usual.
        providerB.serveScore(score(16, 1, 102, 2, "12.5", "2026-10-22T14:03:40Z"));
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot"), item("b2", 76, 1, "four")));
        poll();
        getScore().andExpect(jsonPath("$.runs").value(102));
        getCommentary().andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    void scoreAndCommentaryFailIndependently() throws Exception {
        providerB.failScore(503);
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot")));

        PollOutcome outcome = poll();

        assertThat(outcome.score().ok()).isFalse();
        assertThat(outcome.commentary().applied()).isEqualTo(1);
        getScore().andExpect(jsonPath("$.runs").isEmpty());
        getCommentary().andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void evolvingMatchAppliesNewerScoreNewBallAndCorrection() throws Exception {
        providerB.serveScore(score(15, 1, 98, 2, "12.4", "2026-10-22T14:03:11Z"));
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot")));
        poll();

        providerB.serveScore(score(15, 2, 99, 2, "12.4", "2026-10-22T14:03:20Z"));    // score correction
        providerB.serveCommentary(commentary(
                item("b1", 75, 2, "dot, beaten outside off"),                          // commentary correction
                item("b2", 76, 1, "four")));                                           // new ball
        PollOutcome outcome = poll();

        assertThat(outcome.score().applied()).isEqualTo(1);
        assertThat(outcome.commentary().applied()).isEqualTo(2);
        getScore().andExpect(jsonPath("$.runs").value(99));
        getCommentary()
                .andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2")))
                .andExpect(jsonPath("$.items[0].text").value("dot, beaten outside off"));
    }

    @Test
    void invalidResponsesAreRejectedWithoutStoringAnything() throws Exception {
        providerB.serveScore("{\"provider\":\"provider-b\",\"providerMatchId\":\"b-match-1001\",\"snapshot\":{}}");
        providerB.serveCommentary(commentary(item("b1", 75, 1, "dot")).replace("b-match-1001", "b-match-7"));
        PollOutcome missingFields = poll();
        assertThat(missingFields.score().ok()).isFalse();
        assertThat(missingFields.commentary().error()).contains("b-match-7");

        providerB.serveScore("not json");
        assertThat(poll().score().ok()).isFalse();

        getScore().andExpect(jsonPath("$.runs").isEmpty());
        getCommentary().andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void precedenceServesPrimaryProviderOnceItHasDataAndNeverMixesProviders() throws Exception {
        // Only Provider B has data: the client view comes from B.
        providerB.serveScore(score(50, 1, 120, 3, "15.0", "2026-10-22T14:30:00Z"));
        providerB.serveCommentary(commentary(item("inn1-15.0", 90, 1, "B text")));
        poll();
        getScore().andExpect(jsonPath("$.source").value("provider-b")).andExpect(jsonPath("$.runs").value(120));

        // Provider A (primary) sends data: the view switches to A for both score and commentary,
        // even though B's sequence number is larger. Sequences are never compared across providers.
        push(event("d1", snapshot(3, 1, 110, 3, "14.2"), ball("inn1-14.2", 3, 1, "A text")));
        getScore().andExpect(jsonPath("$.source").value("provider-a")).andExpect(jsonPath("$.runs").value(110));
        getCommentary()
                .andExpect(jsonPath("$.source").value("provider-a"))
                .andExpect(jsonPath("$.items[*].text").value(contains("A text")));

        // While the primary is failing to send anything new, its last good state is still served.
        providerB.serveScore(score(51, 1, 126, 3, "15.1", "2026-10-22T14:30:30Z"));
        poll();
        getScore().andExpect(jsonPath("$.source").value("provider-a")).andExpect(jsonPath("$.runs").value(110));
    }
}
