package com.fancode.aggregator;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Boots the full aggregator against a temporary SQLite file. Ingested state is wiped before each test;
 * the configured match catalog is kept.
 */
@SpringBootTest(properties = "aggregator.provider-b.polling-enabled=false")
@AutoConfigureMockMvc
public abstract class AggregatorTestSupport {

    private static final Path DB_DIR;

    static {
        try {
            DB_DIR = Files.createTempDirectory("aggregator-test");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("aggregator.db-path", () -> DB_DIR.resolve("aggregator.db").toString());
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void wipeIngestedState() {
        jdbc.update("DELETE FROM snapshots");
        jdbc.update("DELETE FROM commentary");
        jdbc.update("DELETE FROM processed_deliveries");
    }

    protected ResultActions push(String body) throws Exception {
        return mvc.perform(post("/webhooks/provider-a").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions getScore() throws Exception {
        return mvc.perform(get("/matches/match-1001/score"));
    }

    protected ResultActions getCommentary() throws Exception {
        return mvc.perform(get("/matches/match-1001/commentary"));
    }
}
