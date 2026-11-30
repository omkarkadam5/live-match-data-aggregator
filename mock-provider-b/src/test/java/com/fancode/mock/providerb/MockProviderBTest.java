package com.fancode.mock.providerb;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks that the default script produces each scenario the assignment requires, deterministically. */
@SpringBootTest(properties = "mock.auto-advance-interval=0s")
@AutoConfigureMockMvc
class MockProviderBTest {

    private static final String SCORE = "/provider/matches/b-match-1001/score";
    private static final String COMMENTARY = "/provider/matches/b-match-1001/commentary";

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void reset() throws Exception {
        mvc.perform(post("/control/reset"));
    }

    private void jump(int step) throws Exception {
        mvc.perform(post("/control/steps/" + step)).andExpect(status().isOk());
    }

    private String body(String path) throws Exception {
        return mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void servesScoreAndCommentaryInProviderFormat() throws Exception {
        jump(3);
        mvc.perform(get(SCORE))
                .andExpect(jsonPath("$.provider").value("provider-b"))
                .andExpect(jsonPath("$.providerMatchId").value("b-match-1001"))
                .andExpect(jsonPath("$.snapshot.sequence").value(13))
                .andExpect(jsonPath("$.snapshot.runs").value(4))
                .andExpect(jsonPath("$.snapshot.overs").value("0.2"))
                .andExpect(jsonPath("$.snapshot.asOf").value("2026-10-22T14:01:30Z"));
        mvc.perform(get(COMMENTARY))
                .andExpect(jsonPath("$.items[*].ballId").value(contains("inn1-0.1", "inn1-0.2")))
                .andExpect(jsonPath("$.items[1].occurredAt").value("2026-10-22T14:01:30Z"));
    }

    @Test
    void unchangedStepServesIdenticalBodies() throws Exception {
        jump(3);
        String score = body(SCORE);
        String commentary = body(COMMENTARY);
        jump(4);
        mvc.perform(get(SCORE)).andExpect(content().string(score));
        mvc.perform(get(COMMENTARY)).andExpect(content().string(commentary));
    }

    @Test
    void newerScoreAndNewCommentaryItem() throws Exception {
        jump(5);
        mvc.perform(get(SCORE)).andExpect(jsonPath("$.snapshot.sequence").value(14));
        mvc.perform(get(COMMENTARY)).andExpect(jsonPath("$.items", hasSize(3)));
    }

    @Test
    void outageReturns503OnBothEndpoints() throws Exception {
        jump(6);
        mvc.perform(get(SCORE)).andExpect(status().isServiceUnavailable());
        mvc.perform(get(COMMENTARY)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void staleStepServesAnOlderTupleWithARecentTimestamp() throws Exception {
        jump(8);
        mvc.perform(get(SCORE)).andExpect(jsonPath("$.snapshot.sequence").value(15));
        jump(9);
        mvc.perform(get(SCORE))
                .andExpect(jsonPath("$.snapshot.sequence").value(14))                 // older than 15
                .andExpect(jsonPath("$.snapshot.asOf").value("2026-10-22T14:04:30Z")); // newer than step 8's asOf
        mvc.perform(get(COMMENTARY)).andExpect(jsonPath("$.items", hasSize(3)));   // the 0.4 ball is missing
    }

    @Test
    void commentaryAndScoreCorrections() throws Exception {
        jump(10);
        mvc.perform(get(COMMENTARY))
                .andExpect(jsonPath("$.items[1].ballId").value("inn1-0.2"))
                .andExpect(jsonPath("$.items[1].revision").value(2));
        jump(11);
        mvc.perform(get(SCORE))
                .andExpect(jsonPath("$.snapshot.sequence").value(16))
                .andExpect(jsonPath("$.snapshot.revision").value(2));
    }

    @Test
    void stopsAtLastStepAndRejectsUnknownMatch() throws Exception {
        jump(15);
        mvc.perform(post("/control/advance")).andExpect(jsonPath("$.step").value(15));
        mvc.perform(get(SCORE)).andExpect(jsonPath("$.snapshot.status").value("completed"));
        mvc.perform(post("/control/steps/99")).andExpect(status().isBadRequest());
        mvc.perform(get("/provider/matches/nope/score")).andExpect(status().isNotFound());
    }
}
