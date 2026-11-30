package com.fancode.aggregator.ingest.poll;

import com.fancode.aggregator.config.AggregatorProperties;
import com.fancode.aggregator.config.AggregatorProperties.ProviderBProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;

/**
 * HTTP client for Provider B. Any non-2xx status, timeout, connection failure or unreadable body
 * surfaces as a {@link RestClientException}.
 */
@Component
public class ProviderBClient {

    private final RestClient rest;

    public ProviderBClient(AggregatorProperties properties, RestClient.Builder builder) {
        ProviderBProperties config = properties.providerB();
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(config.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(http);
        requestFactory.setReadTimeout(config.readTimeout());

        this.rest = builder
                .baseUrl(config.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();
    }

    public ProviderBResponses.ScoreResponse fetchScore(String providerMatchId) {
        return rest.get().uri("/provider/matches/{id}/score", providerMatchId)
                .retrieve()
                .body(ProviderBResponses.ScoreResponse.class);
    }

    public ProviderBResponses.CommentaryResponse fetchCommentary(String providerMatchId) {
        return rest.get().uri("/provider/matches/{id}/commentary", providerMatchId)
                .retrieve()
                .body(ProviderBResponses.CommentaryResponse.class);
    }
}
