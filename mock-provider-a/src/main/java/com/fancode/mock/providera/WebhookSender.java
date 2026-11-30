package com.fancode.mock.providera;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

/**
 * Sends one webhook delivery with at-least-once semantics, the way a real provider would:
 * <ul>
 *   <li>2xx: acknowledged, done.</li>
 *   <li>4xx: rejected, retrying the same body cannot help, so give up.</li>
 *   <li>5xx or no response (crash, timeout, connection refused): retry the same body, so the same deliveryId.</li>
 * </ul>
 */
@Component
public class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    public enum Status { DELIVERED, REJECTED, GAVE_UP }

    public record Result(Status status, int attempts, int httpStatus, String body) {
    }

    private record Response(int status, String body) {
    }

    private final RestClient rest;
    private final MockAProperties properties;

    public WebhookSender(RestClient.Builder builder, MockAProperties properties) {
        this.rest = builder.build();
        this.properties = properties;
    }

    public Result send(String deliveryId, String body) {
        int lastStatus = 0;
        String lastBody = null;
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                Response response = rest.post()
                        .uri(properties.targetUrl())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .exchange((request, res) -> new Response(res.getStatusCode().value(),
                                new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
                lastStatus = response.status();
                lastBody = response.body();
                if (lastStatus >= 200 && lastStatus < 300) {
                    return new Result(Status.DELIVERED, attempt, lastStatus, lastBody);
                }
                if (lastStatus >= 400 && lastStatus < 500) {
                    return new Result(Status.REJECTED, attempt, lastStatus, lastBody);
                }
                log.warn("{}: attempt {} got HTTP {}, will retry", deliveryId, attempt, lastStatus);
            } catch (ResourceAccessException e) {
                lastStatus = 0;
                lastBody = describe(e);
                log.warn("{}: attempt {} got no response ({}), will retry", deliveryId, attempt, lastBody);
            }
            if (attempt < properties.maxAttempts()) {
                sleep(properties.retryBackoff().toMillis());
            }
        }
        return new Result(Status.GAVE_UP, properties.maxAttempts(), lastStatus, lastBody);
    }

    private static String describe(Exception e) {
        Throwable cause = e.getCause() == null ? e : e.getCause();
        return cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : ": " + cause.getMessage());
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
    }
}
