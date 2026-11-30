package com.fancode.aggregator.config;

import com.fancode.aggregator.domain.Provider;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@ConfigurationProperties("aggregator")
public record AggregatorProperties(
        String dbPath,
        List<Provider> providerPrecedence,
        List<MatchConfig> matches,
        @DefaultValue ProviderBProperties providerB) {

    public record MatchConfig(String id, String name, Map<Provider, String> providerMatchIds) {
    }

    public record ProviderBProperties(
            @DefaultValue("true") boolean pollingEnabled,
            @DefaultValue("http://localhost:8081") URI baseUrl,
            @DefaultValue("2s") Duration pollInterval,
            @DefaultValue("1s") Duration connectTimeout,
            @DefaultValue("2s") Duration readTimeout) {
    }
}
