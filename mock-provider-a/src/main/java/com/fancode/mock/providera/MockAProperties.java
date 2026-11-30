package com.fancode.mock.providera;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("mock-a")
public record MockAProperties(URI targetUrl, String scenario, Duration delay, int maxAttempts,
                              Duration retryBackoff) {
}
