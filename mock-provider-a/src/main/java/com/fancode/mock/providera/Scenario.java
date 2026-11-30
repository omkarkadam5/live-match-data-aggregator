package com.fancode.mock.providera;

import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * A scripted list of webhook deliveries, sent in list order. Order in the file is the arrival order the aggregator
 * sees, which is how out-of-order and delayed delivery are scripted. Each event is sent exactly as written.
 */
public record Scenario(String name, String description, List<Delivery> deliveries) {

    public record Delivery(String note, JsonNode event) {

        public String deliveryId() {
            return event.path("deliveryId").asString();
        }
    }
}
