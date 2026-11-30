package com.fancode.mock.providera;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSenderTest {

    private final Deque<Integer> statuses = new ArrayDeque<>();
    private final List<String> receivedBodies = new ArrayList<>();
    private HttpServer server;

    private WebhookSender sender(int maxAttempts) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hook", exchange -> {
            receivedBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int status = statuses.isEmpty() ? 200 : statuses.poll();
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        URI target = URI.create("http://localhost:" + server.getAddress().getPort() + "/hook");
        return new WebhookSender(RestClient.builder(),
                new MockAProperties(target, "match", Duration.ZERO, maxAttempts, Duration.ofMillis(1)));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void retriesServerErrorsWithTheSameBody() throws IOException {
        statuses.addAll(List.of(503, 500));
        WebhookSender.Result result = sender(5).send("d1", "{\"deliveryId\":\"d1\"}");

        assertThat(result.status()).isEqualTo(WebhookSender.Status.DELIVERED);
        assertThat(result.attempts()).isEqualTo(3);
        assertThat(receivedBodies).containsExactly(
                "{\"deliveryId\":\"d1\"}", "{\"deliveryId\":\"d1\"}", "{\"deliveryId\":\"d1\"}");
    }

    @Test
    void doesNotRetryClientErrors() throws IOException {
        statuses.add(400);
        WebhookSender.Result result = sender(5).send("d1", "{}");

        assertThat(result.status()).isEqualTo(WebhookSender.Status.REJECTED);
        assertThat(receivedBodies).hasSize(1);
    }

    @Test
    void givesUpAfterMaxAttempts() throws IOException {
        statuses.addAll(List.of(503, 503, 503));
        WebhookSender.Result result = sender(3).send("d1", "{}");

        assertThat(result.status()).isEqualTo(WebhookSender.Status.GAVE_UP);
        assertThat(receivedBodies).hasSize(3);
    }
}
