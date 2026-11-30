package com.fancode.mock.providerb.script;

import com.fancode.mock.providerb.MockProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Holds the current step of the scripted match. Moves forward on a timer (if enabled) and through the
 * control endpoints. Stops at the last step.
 */
@Component
public class MatchClock implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(MatchClock.class);

    private final MatchTimeline timeline;
    private final MockProperties properties;
    private final AtomicInteger currentStep = new AtomicInteger();
    private ScheduledExecutorService ticker;

    public MatchClock(MockProperties properties, ResourceLoader resources, JsonMapper json) {
        this.properties = properties;
        try (InputStream in = resources.getResource(properties.script()).getInputStream()) {
            this.timeline = MatchTimeline.from(json.readValue(in, MatchScript.class));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read match script " + properties.script(), e);
        }
    }

    public MatchTimeline timeline() {
        return timeline;
    }

    public int currentStep() {
        return currentStep.get();
    }

    public MatchTimeline.StepResponse currentResponse() {
        return timeline.at(currentStep.get());
    }

    public int advance() {
        int step = currentStep.updateAndGet(s -> Math.min(s + 1, timeline.size() - 1));
        log.info("step {}: {}", step, timeline.at(step).name());
        return step;
    }

    public int jumpTo(int step) {
        if (step < 0 || step >= timeline.size()) {
            throw new IllegalArgumentException("Step must be between 0 and " + (timeline.size() - 1));
        }
        currentStep.set(step);
        log.info("step {}: {}", step, timeline.at(step).name());
        return step;
    }

    @Override
    public void start() {
        long millis = properties.autoAdvanceInterval() == null ? 0 : properties.autoAdvanceInterval().toMillis();
        log.info("step 0: {} (auto-advance {})", timeline.at(0).name(), millis > 0 ? millis + "ms" : "off");
        if (millis > 0) {
            ticker = Executors.newSingleThreadScheduledExecutor(r -> new Thread(r, "match-clock"));
            ticker.scheduleAtFixedRate(() -> {
                if (currentStep.get() < timeline.size() - 1) {
                    advance();
                }
            }, millis, millis, TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public void stop() {
        if (ticker != null) {
            ticker.shutdownNow();
            ticker = null;
        }
    }

    @Override
    public boolean isRunning() {
        return ticker != null;
    }
}
