package com.fancode.mock.providerb;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("mock")
public record MockProperties(String script, Duration autoAdvanceInterval) {
}
