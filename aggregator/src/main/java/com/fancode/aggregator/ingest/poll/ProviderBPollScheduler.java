package com.fancode.aggregator.ingest.poll;

import com.fancode.aggregator.config.AggregatorProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Runs {@link ProviderBPoller#pollAll()} on a fixed delay: the next poll starts a full interval after the previous
 * one finished, so polls never overlap. Started and stopped with the application context.
 */
@Component
@ConditionalOnProperty(prefix = "aggregator.provider-b", name = "polling-enabled", havingValue = "true",
        matchIfMissing = true)
public class ProviderBPollScheduler implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ProviderBPollScheduler.class);

    private final ProviderBPoller poller;
    private final Duration interval;
    private ScheduledExecutorService executor;

    public ProviderBPollScheduler(ProviderBPoller poller, AggregatorProperties properties) {
        this.poller = poller;
        this.interval = properties.providerB().pollInterval();
    }

    @Override
    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(r -> new Thread(r, "provider-b-poller"));
        executor.scheduleWithFixedDelay(this::pollSafely, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
        log.info("polling provider-b every {}", interval);
    }

    /** An exception escaping a scheduled task would cancel all later runs, so nothing may escape. */
    private void pollSafely() {
        try {
            poller.pollAll();
        } catch (RuntimeException e) {
            log.error("provider-b poll cycle failed; will retry next interval", e);
        }
    }

    @Override
    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    @Override
    public boolean isRunning() {
        return executor != null;
    }
}
