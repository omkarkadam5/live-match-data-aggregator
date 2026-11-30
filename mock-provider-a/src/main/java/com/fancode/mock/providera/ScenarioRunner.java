package com.fancode.mock.providera;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Replays the configured scenario, one delivery at a time, in file order. */
@Component
public class ScenarioRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(ScenarioRunner.class);

    private final MockAProperties properties;
    private final ScenarioLoader loader;
    private final WebhookSender sender;
    private final JsonMapper json;
    private int failures;

    public ScenarioRunner(MockAProperties properties, ScenarioLoader loader, WebhookSender sender, JsonMapper json) {
        this.properties = properties;
        this.loader = loader;
        this.sender = sender;
        this.json = json;
    }

    @Override
    public void run(ApplicationArguments args) {
        Scenario scenario = loader.load(properties.scenario());
        log.info("scenario '{}': {} deliveries to {}", scenario.name(), scenario.deliveries().size(),
                properties.targetUrl());
        log.info("{}", scenario.description());

        int n = 0;
        for (Scenario.Delivery delivery : scenario.deliveries()) {
            n++;
            WebhookSender.Result result = sender.send(delivery.deliveryId(), json.writeValueAsString(delivery.event()));
            log.info("[{}/{}] {} ({}) -> {} HTTP {} {}", n, scenario.deliveries().size(), delivery.deliveryId(),
                    delivery.note(), result.status(), result.httpStatus(), result.body());
            if (result.status() != WebhookSender.Status.DELIVERED) {
                failures++;
            }
            if (n < scenario.deliveries().size()) {
                WebhookSender.sleep(properties.delay().toMillis());
            }
        }
        log.info("done: {} delivered, {} failed", scenario.deliveries().size() - failures, failures);
    }

    @Override
    public int getExitCode() {
        return failures == 0 ? 0 : 1;
    }
}
