package com.fancode.aggregator;

import com.fancode.aggregator.api.ApiViews.CommentaryView;
import com.fancode.aggregator.api.ApiViews.ScoreView;
import com.fancode.aggregator.domain.MatchStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.nio.file.Path;

import static com.fancode.aggregator.ProviderAEvents.ball;
import static com.fancode.aggregator.ProviderAEvents.event;
import static com.fancode.aggregator.ProviderAEvents.snapshot;
import static org.assertj.core.api.Assertions.assertThat;

/** Stops the whole application and starts a new one on the same database file. */
class RestartTest {

    @TempDir
    Path dir;

    @Test
    void storedScoreStatusAndCommentarySurviveARestart() {
        String dbPath = dir.resolve("aggregator.db").toString();

        try (ConfigurableApplicationContext first = start(dbPath)) {
            RestClient client = client(first);
            pushTo(client, event("d1", snapshot(1, 1, 4, 0, "0.4"), ball("b1", 1, 1, "four")));
            pushTo(client, event("d2", snapshot(2, 1, "innings_break", 4, 1, "0.5"), ball("b2", 2, 1, "out")));
            pushTo(client, event("d3", null, ball("b2", 2, 2, "out, review stays out")));
        }

        try (ConfigurableApplicationContext second = start(dbPath)) {
            RestClient client = client(second);

            ScoreView score = client.get().uri("/matches/match-1001/score").retrieve().body(ScoreView.class);
            assertThat(score.status()).isEqualTo(MatchStatus.INNINGS_BREAK);
            assertThat(score.runs()).isEqualTo(4);
            assertThat(score.wickets()).isEqualTo(1);
            assertThat(score.overs()).isEqualTo("0.5");

            CommentaryView commentary =
                    client.get().uri("/matches/match-1001/commentary").retrieve().body(CommentaryView.class);
            assertThat(commentary.items()).extracting(i -> i.ballId()).containsExactly("b1", "b2");
            assertThat(commentary.items().get(1).text()).isEqualTo("out, review stays out");

            // Processed delivery ids survive too: a retry after the restart is still a duplicate.
            String retry = pushTo(client, event("d2", snapshot(2, 1, 4, 1, "0.5"), ball("b2", 2, 1, "out")));
            assertThat(retry).contains("\"result\":\"duplicate\"");
        }
    }

    private static ConfigurableApplicationContext start(String dbPath) {
        return new SpringApplicationBuilder(AggregatorApplication.class)
                .properties("aggregator.db-path=" + dbPath, "server.port=0", "aggregator.provider-b.polling-enabled=false")
                .run();
    }

    private static RestClient client(ConfigurableApplicationContext context) {
        String port = context.getEnvironment().getProperty("local.server.port");
        return RestClient.create("http://localhost:" + port);
    }

    private static String pushTo(RestClient client, String body) {
        return client.post().uri("/webhooks/provider-a")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }
}
