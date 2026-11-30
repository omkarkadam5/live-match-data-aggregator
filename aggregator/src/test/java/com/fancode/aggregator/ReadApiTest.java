package com.fancode.aggregator;

import org.junit.jupiter.api.Test;

import static com.fancode.aggregator.ProviderAEvents.ball;
import static com.fancode.aggregator.ProviderAEvents.event;
import static com.fancode.aggregator.ProviderAEvents.snapshot;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReadApiTest extends AggregatorTestSupport {

    @Test
    void knownMatchBeforeAnyDataHasEmptyScoreAndCommentary() throws Exception {
        mvc.perform(get("/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].matchId").value("match-1001"))
                .andExpect(jsonPath("$[0].score").isEmpty());
        getScore().andExpect(status().isOk()).andExpect(jsonPath("$.status").isEmpty());
        getCommentary().andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void matchListAndDetailIncludeStatusAndScore() throws Exception {
        push(event("d1", snapshot(1, 1, 98, 2, "12.4"), ball("b1", 1, 1, "four")));

        mvc.perform(get("/matches"))
                .andExpect(jsonPath("$[0].status").value("live"))
                .andExpect(jsonPath("$[0].score.runs").value(98))
                .andExpect(jsonPath("$[0].score.wickets").value(2))
                .andExpect(jsonPath("$[0].score.overs").value("12.4"));
        mvc.perform(get("/matches/match-1001"))
                .andExpect(jsonPath("$.status").value("live"))
                .andExpect(jsonPath("$.score.runs").value(98))
                .andExpect(jsonPath("$.source").value("provider-a"));
    }

    @Test
    void unknownMatchIsNotFound() throws Exception {
        mvc.perform(get("/matches/nope")).andExpect(status().isNotFound());
        mvc.perform(get("/matches/nope/score")).andExpect(status().isNotFound());
        mvc.perform(get("/matches/nope/commentary")).andExpect(status().isNotFound());
    }
}
