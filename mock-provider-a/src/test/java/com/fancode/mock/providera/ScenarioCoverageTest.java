package com.fancode.mock.providera;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The default scenario must deterministically contain every push behaviour the assignment asks for. */
class ScenarioCoverageTest {

    private final List<Scenario.Delivery> deliveries = load("match").deliveries();

    @Test
    void startsWithOrderedDelivery() {
        long previous = -1;
        for (Scenario.Delivery d : deliveries.subList(0, 4)) {
            long sequence = d.event().path("snapshot").path("sequence").asLong();
            assertThat(sequence).isGreaterThan(previous);
            previous = sequence;
        }
    }

    @Test
    void containsARepeatedDeliveryId() {
        Set<String> seen = new HashSet<>();
        assertThat(deliveries).anyMatch(d -> !seen.add(d.deliveryId()));
    }

    @Test
    void containsOutOfOrderCommentary() {
        long highest = -1;
        boolean outOfOrder = false;
        for (Scenario.Delivery d : deliveries) {
            JsonNode c = d.event().path("commentary");
            if (c.isMissingNode() || c.path("revision").asInt() > 1) {
                continue;
            }
            long sequence = c.path("sequence").asLong();
            outOfOrder |= sequence < highest;
            highest = Math.max(highest, sequence);
        }
        assertThat(outOfOrder).isTrue();
    }

    @Test
    void containsADelayedOlderSnapshot() {
        long[] newest = {-1, -1};
        boolean older = false;
        for (Scenario.Delivery d : deliveries) {
            JsonNode s = d.event().path("snapshot");
            if (s.isMissingNode()) {
                continue;
            }
            long seq = s.path("sequence").asLong();
            long rev = s.path("revision").asLong();
            boolean newer = seq > newest[0] || (seq == newest[0] && rev > newest[1]);
            older |= seq < newest[0];
            if (newer) {
                newest = new long[]{seq, rev};
            }
        }
        assertThat(older).isTrue();
    }

    @Test
    void containsACorrectionWithANewDeliveryIdSameBallIdAndHigherRevision() {
        Map<String, Integer> revisionByBall = new HashMap<>();
        Set<String> deliveryIds = new HashSet<>();
        boolean correction = false;
        for (Scenario.Delivery d : deliveries) {
            boolean newDelivery = deliveryIds.add(d.deliveryId());
            JsonNode c = d.event().path("commentary");
            if (c.isMissingNode()) {
                continue;
            }
            String ballId = c.path("ballId").asString();
            int revision = c.path("revision").asInt();
            Integer previous = revisionByBall.get(ballId);
            correction |= newDelivery && previous != null && revision > previous;
            revisionByBall.merge(ballId, revision, Math::max);
        }
        assertThat(correction).isTrue();
    }

    @Test
    void everyScenarioLoads() {
        assertThat(load("worked-example").deliveries()).hasSize(6);
        assertThat(ScenarioLoader.location("match")).isEqualTo("classpath:scenarios/match.json");
        assertThat(ScenarioLoader.location("/tmp/x.json")).isEqualTo("file:/tmp/x.json");
    }

    private static Scenario load(String name) {
        try (InputStream in = ScenarioCoverageTest.class.getResourceAsStream("/scenarios/" + name + ".json")) {
            return JsonMapper.builder().build().readValue(in, Scenario.class);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
