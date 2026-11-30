package com.fancode.mock.providerb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Mock polling provider. Serves score and commentary for a scripted, evolving match.
 * The script is a fixed list of steps; only the pace of moving between steps depends on time.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MockProviderBApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockProviderBApplication.class, args);
    }
}
