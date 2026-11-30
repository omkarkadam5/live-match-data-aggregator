package com.fancode.mock.providera;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Mock push provider. Runs as a CLI: replays a scripted scenario of webhook deliveries against the aggregator,
 * in file order, then exits. Exit code 1 if any delivery could not be delivered.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MockProviderAApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(MockProviderAApplication.class, args)));
    }
}
