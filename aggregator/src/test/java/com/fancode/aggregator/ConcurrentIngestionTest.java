package com.fancode.aggregator;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.MatchStatus;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;
import com.fancode.aggregator.ingest.DeliveryOutcome;
import com.fancode.aggregator.ingest.IngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** The snapshot, revision and duplicate rules must hold when updates for one match are processed concurrently. */
class ConcurrentIngestionTest extends AggregatorTestSupport {

    @Autowired
    IngestionService ingestion;

    @Test
    void concurrentSnapshotsAndCorrectionsEndAtTheNewestVersion() throws Exception {
        List<Callable<DeliveryOutcome>> tasks = new ArrayList<>();
        for (int seq = 1; seq <= 40; seq++) {
            for (int rev = 1; rev <= 3; rev++) {
                Snapshot s = new Snapshot(seq, rev, MatchStatus.LIVE, 1, seq * 10 + rev, 0, "0.1", null);
                Ball b = new Ball("ball-" + seq, seq, rev, 1, 0, 1, "text " + seq + " rev " + rev, null);
                String deliveryId = "d-" + seq + "-" + rev;
                tasks.add(() -> ingestion.ingestDelivery(Provider.PROVIDER_A, deliveryId, "a-match-1001", s, b));
            }
        }
        Collections.shuffle(tasks, new Random(42));

        runConcurrently(tasks);

        Integer runs = jdbc.queryForObject(
                "SELECT runs FROM snapshots WHERE match_id = 'match-1001' AND provider = 'provider-a'", Integer.class);
        assertThat(runs).isEqualTo(403); // (40, 3)
        List<String> texts = jdbc.queryForList(
                "SELECT text FROM commentary WHERE match_id = 'match-1001' ORDER BY sequence", String.class);
        assertThat(texts).hasSize(40).allMatch(t -> t.endsWith("rev 3"));
    }

    @Test
    void concurrentRetriesOfOneDeliveryAreProcessedExactlyOnce() throws Exception {
        Ball b = new Ball("ball-1", 1, 1, 1, 0, 1, "four", null);
        List<Callable<DeliveryOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> ingestion.ingestDelivery(Provider.PROVIDER_A, "same-id", "a-match-1001", null, b));
        }

        List<DeliveryOutcome> outcomes = runConcurrently(tasks);

        assertThat(outcomes).filteredOn(o -> !o.duplicate()).hasSize(1);
        assertThat(outcomes).filteredOn(DeliveryOutcome::duplicate).hasSize(19);
    }

    private static <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<T> results = new ArrayList<>();
            for (Future<T> f : pool.invokeAll(tasks)) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }
}
