package com.fancode.aggregator.ingest.poll;

import com.fancode.aggregator.config.AggregatorProperties;
import com.fancode.aggregator.domain.ApplyOutcome;
import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.ingest.IngestionService;
import com.fancode.aggregator.ingest.IngestionService.BatchOutcome;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One poll cycle against Provider B: fetch score and commentary for every mapped match and feed them through the
 * same {@link IngestionService} rules as the push path.
 *
 * <p>A failed or invalid response stores nothing, so the last good state stays available to clients.
 * Scheduling lives in {@link ProviderBPollScheduler}; tests call {@link #pollAll()} directly.
 */
@Component
public class ProviderBPoller {

    private static final Logger log = LoggerFactory.getLogger(ProviderBPoller.class);
    private static final Provider PROVIDER = Provider.PROVIDER_B;

    private final List<String> providerMatchIds;
    private final ProviderBClient client;
    private final IngestionService ingestion;
    private final Validator validator;

    public ProviderBPoller(AggregatorProperties properties, ProviderBClient client, IngestionService ingestion,
                           Validator validator) {
        this.providerMatchIds = properties.matches().stream()
                .map(m -> m.providerMatchIds().get(PROVIDER))
                .filter(Objects::nonNull)
                .toList();
        this.client = client;
        this.ingestion = ingestion;
        this.validator = validator;
    }

    public List<PollOutcome> pollAll() {
        return providerMatchIds.stream().map(this::pollMatch).toList();
    }

    public PollOutcome pollMatch(String providerMatchId) {
        PollOutcome outcome = new PollOutcome(providerMatchId, pollScore(providerMatchId),
                pollCommentary(providerMatchId));
        if (outcome.score().applied() + outcome.commentary().applied() > 0) {
            log.info("provider-b match={} score={} commentary={}", providerMatchId, outcome.score(),
                    outcome.commentary());
        } else {
            log.debug("provider-b match={} score={} commentary={}", providerMatchId, outcome.score(),
                    outcome.commentary());
        }
        return outcome;
    }

    private PollOutcome.Part pollScore(String providerMatchId) {
        ProviderBResponses.ScoreResponse response;
        try {
            response = client.fetchScore(providerMatchId);
        } catch (RestClientException e) {
            return failed("score", providerMatchId, describe(e));
        }
        String problem = check(response, response == null ? null : response.provider(),
                response == null ? null : response.providerMatchId(), providerMatchId);
        if (problem != null) {
            return failed("score", providerMatchId, problem);
        }
        ApplyOutcome result = ingestion.ingestPolledSnapshot(PROVIDER, providerMatchId,
                response.snapshot().toDomain());
        return result == ApplyOutcome.APPLIED ? PollOutcome.Part.ok(1, 0) : PollOutcome.Part.ok(0, 1);
    }

    private PollOutcome.Part pollCommentary(String providerMatchId) {
        ProviderBResponses.CommentaryResponse response;
        try {
            response = client.fetchCommentary(providerMatchId);
        } catch (RestClientException e) {
            return failed("commentary", providerMatchId, describe(e));
        }
        String problem = check(response, response == null ? null : response.provider(),
                response == null ? null : response.providerMatchId(), providerMatchId);
        if (problem != null) {
            return failed("commentary", providerMatchId, problem);
        }
        List<Ball> balls = response.items().stream().map(ProviderBResponses.CommentaryItem::toDomain).toList();
        BatchOutcome result = ingestion.ingestPolledCommentary(PROVIDER, providerMatchId, balls);
        return PollOutcome.Part.ok(result.applied(), result.ignored());
    }

    /** Returns a description of what is wrong with the response, or null if it can be ingested. */
    private String check(Object response, String provider, String responseMatchId, String expectedMatchId) {
        if (response == null) {
            return "empty response body";
        }
        Set<ConstraintViolation<Object>> violations = validator.validate(response);
        if (!violations.isEmpty()) {
            return "invalid response: " + violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));
        }
        if (!PROVIDER.id().equals(provider)) {
            return "unexpected provider '" + provider + "'";
        }
        if (!expectedMatchId.equals(responseMatchId)) {
            return "response is for match '" + responseMatchId + "', expected '" + expectedMatchId + "'";
        }
        return null;
    }

    private static String describe(RestClientException e) {
        if (e instanceof RestClientResponseException http) {
            return "HTTP " + http.getStatusCode().value();
        }
        Throwable cause = e.getCause() == null ? e : e.getCause();
        return cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : ": " + cause.getMessage());
    }

    private static PollOutcome.Part failed(String endpoint, String providerMatchId, String error) {
        log.warn("provider-b {} poll failed for match={}: {}; keeping last stored state", endpoint, providerMatchId,
                error);
        return PollOutcome.Part.failed(error);
    }
}
