package com.fancode.aggregator.ingest.push;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;
import com.fancode.aggregator.ingest.DeliveryOutcome;
import com.fancode.aggregator.ingest.IngestionService;
import com.fancode.aggregator.ingest.UnknownProviderMatchException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Webhook receiver for Provider A.
 *
 * <ul>
 *   <li>200: processed and committed, or a duplicate of an already processed delivery. Do not retry.</li>
 *   <li>400: malformed payload. Retrying the same body will not help.</li>
 *   <li>422: unknown providerMatchId. Nothing was stored.</li>
 *   <li>5xx or no response: not processed (or unknown). Retry with the same deliveryId; that is safe.</li>
 * </ul>
 * The response is written only after the transaction commits.
 */
@RestController
@RequestMapping("/webhooks/provider-a")
public class ProviderAWebhookController {

    private static final Logger log = LoggerFactory.getLogger(ProviderAWebhookController.class);

    private final IngestionService ingestion;

    public ProviderAWebhookController(IngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @PostMapping
    public WebhookResponse receive(@Valid @RequestBody ProviderAEvent event) {
        if (!Provider.PROVIDER_A.id().equals(event.provider())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This endpoint accepts provider '" + Provider.PROVIDER_A.id() + "' only");
        }

        Snapshot snapshot = event.snapshot() == null ? null : event.snapshot().toDomain(event.occurredAt());
        Ball ball = event.commentary() == null ? null : event.commentary().toDomain(event.occurredAt());

        DeliveryOutcome outcome;
        try {
            outcome = ingestion.ingestDelivery(
                    Provider.PROVIDER_A, event.deliveryId(), event.providerMatchId(), snapshot, ball);
        } catch (UnknownProviderMatchException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
        }

        WebhookResponse response = WebhookResponse.from(event.deliveryId(), outcome);
        log.info("provider-a delivery={} result={} snapshot={} commentary={}",
                response.deliveryId(), response.result(), response.snapshot(), response.commentary());
        return response;
    }
}
