package com.fancode.aggregator;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Replays Mock Provider A's actual scenario files through the webhook and checks the end state each file documents.
 * Keeps the mock's fixtures and the aggregator's behaviour in agreement.
 */
class ScenarioReplayTest extends AggregatorTestSupport {

    private static final Path SCENARIOS = Path.of("..", "mock-provider-a", "src", "main", "resources", "scenarios");

    private void replay(String name) throws Exception {
        JsonNode scenario = JsonMapper.builder().build().readTree(SCENARIOS.resolve(name + ".json").toFile());
        for (JsonNode delivery : scenario.path("deliveries")) {
            push(delivery.path("event").toString()).andExpect(status().isOk());
        }
    }

    @Test
    void workedExampleScenario() throws Exception {
        replay("worked-example");

        getScore()
                .andExpect(jsonPath("$.runs").value(10))
                .andExpect(jsonPath("$.wickets").value(1))
                .andExpect(jsonPath("$.overs").value("1.1"));
        getCommentary()
                .andExpect(jsonPath("$.items[*].ballId").value(contains("b1", "b2", "b3", "b4")))
                .andExpect(jsonPath("$.items[1].text").value("out, review stays out"));
    }

    @Test
    void matchScenario() throws Exception {
        replay("match");

        getScore()
                .andExpect(jsonPath("$.status").value("completed"))
                .andExpect(jsonPath("$.innings").value(2))
                .andExpect(jsonPath("$.runs").value(9))
                .andExpect(jsonPath("$.wickets").value(0))
                .andExpect(jsonPath("$.overs").value("0.2"));
        getCommentary()
                .andExpect(jsonPath("$.items[*].ballId").value(contains(
                        "inn1-0.1", "inn1-0.2", "inn1-0.3", "inn1-0.4", "inn1-0.5", "inn1-0.6", "inn2-0.1", "inn2-0.2")))
                .andExpect(jsonPath("$.items[1].revision").value(2));
    }
}
