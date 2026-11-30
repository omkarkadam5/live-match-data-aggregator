package com.fancode.aggregator;

/** Builds Provider A webhook bodies for tests. Score and ball fields not under test get fixed values. */
public final class ProviderAEvents {

    public static final String MATCH = "a-match-1001";

    private ProviderAEvents() {
    }

    public static String event(String deliveryId, String snapshotJson, String commentaryJson) {
        StringBuilder json = new StringBuilder()
                .append("{\"provider\":\"provider-a\",")
                .append("\"deliveryId\":\"").append(deliveryId).append("\",")
                .append("\"occurredAt\":\"2026-10-22T14:00:00Z\",")
                .append("\"providerMatchId\":\"").append(MATCH).append("\"");
        if (snapshotJson != null) {
            json.append(",\"snapshot\":").append(snapshotJson);
        }
        if (commentaryJson != null) {
            json.append(",\"commentary\":").append(commentaryJson);
        }
        return json.append("}").toString();
    }

    public static String snapshot(long sequence, int revision, int runs, int wickets, String overs) {
        return snapshot(sequence, revision, "live", runs, wickets, overs);
    }

    public static String snapshot(long sequence, int revision, String status, int runs, int wickets, String overs) {
        return """
                {"sequence":%d,"revision":%d,"status":"%s","innings":1,"runs":%d,"wickets":%d,"overs":"%s"}"""
                .formatted(sequence, revision, status, runs, wickets, overs);
    }

    public static String ball(String ballId, long sequence, int revision, String text) {
        return """
                {"ballId":"%s","sequence":%d,"revision":%d,"innings":1,"over":0,"ball":%d,"text":"%s"}"""
                .formatted(ballId, sequence, revision, sequence, text);
    }
}
