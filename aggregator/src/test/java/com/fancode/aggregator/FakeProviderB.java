package com.fancode.aggregator;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

/** A tiny real HTTP server standing in for Provider B, so tests exercise the real HTTP client. */
public final class FakeProviderB implements AutoCloseable {

    public static final String MATCH = "b-match-1001";

    private record Reply(int status, String body) {
    }

    private final HttpServer server;
    private volatile Reply score = new Reply(404, "{}");
    private volatile Reply commentary = new Reply(404, "{}");

    public FakeProviderB() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/provider/matches/" + MATCH + "/score", ex -> reply(ex, score));
        server.createContext("/provider/matches/" + MATCH + "/commentary", ex -> reply(ex, commentary));
        server.start();
    }

    public String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void serveScore(String json) {
        score = new Reply(200, json);
    }

    public void serveCommentary(String json) {
        commentary = new Reply(200, json);
    }

    public void failScore(int status) {
        score = new Reply(status, "{\"error\":\"unavailable\"}");
    }

    public void failCommentary(int status) {
        commentary = new Reply(status, "{\"error\":\"unavailable\"}");
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private static void reply(HttpExchange exchange, Reply reply) throws IOException {
        byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(reply.status(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    // ---- Provider B body builders ----

    public static String score(long sequence, int revision, int runs, int wickets, String overs, String asOf) {
        return """
                {"provider":"provider-b","providerMatchId":"%s","snapshot":{"sequence":%d,"revision":%d,\
                "status":"live","innings":1,"runs":%d,"wickets":%d,"overs":"%s","asOf":"%s"}}"""
                .formatted(MATCH, sequence, revision, runs, wickets, overs, asOf);
    }

    public static String commentary(String... items) {
        return """
                {"provider":"provider-b","providerMatchId":"%s","items":[%s]}"""
                .formatted(MATCH, Arrays.stream(items).collect(Collectors.joining(",")));
    }

    public static String item(String ballId, long sequence, int revision, String text) {
        return """
                {"ballId":"%s","sequence":%d,"revision":%d,"innings":1,"over":0,"ball":1,"text":"%s",\
                "occurredAt":"2026-10-22T14:00:00Z"}"""
                .formatted(ballId, sequence, revision, text);
    }
}
