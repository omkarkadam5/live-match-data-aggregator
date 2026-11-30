package com.fancode.aggregator.ingest;

import com.fancode.aggregator.domain.ApplyOutcome;
import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;
import com.fancode.aggregator.store.CommentaryRepository;
import com.fancode.aggregator.store.DeliveryRepository;
import com.fancode.aggregator.store.MatchRepository;
import com.fancode.aggregator.store.SnapshotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * The single place where ingestion rules are applied. Both the push (webhook) path and the poll path end up here
 * after converting their payloads into {@link Snapshot} and {@link Ball}.
 *
 * <p>Rules:
 * <ul>
 *   <li>A snapshot is stored only if its (sequence, revision) is strictly newer than the stored one for the same
 *       provider and match. Timestamps never decide.</li>
 *   <li>A ball is stored if its ballId is new, or replaces the stored ball if its revision is strictly higher.</li>
 *   <li>Snapshot and ball in the same update are judged independently: a stale snapshot does not stop a new ball.</li>
 *   <li>A pushed delivery is processed at most once per (provider, deliveryId).</li>
 * </ul>
 * The newer-than checks are enforced by conditional upserts in SQL, so they hold under concurrent updates.
 */
@Service
public class IngestionService {

    private final MatchRepository matches;
    private final SnapshotRepository snapshots;
    private final CommentaryRepository commentary;
    private final DeliveryRepository deliveries;
    private final Clock clock;

    public IngestionService(MatchRepository matches, SnapshotRepository snapshots, CommentaryRepository commentary,
                            DeliveryRepository deliveries, Clock clock) {
        this.matches = matches;
        this.snapshots = snapshots;
        this.commentary = commentary;
        this.deliveries = deliveries;
        this.clock = clock;
    }

    /**
     * Processes one pushed delivery atomically: the delivery id is recorded in the same transaction as the state
     * changes, so after a crash either both are stored or neither is, and the provider's retry is safe.
     *
     * @param snapshot may be null when the delivery carries only commentary
     * @param ball     may be null when the delivery carries only a snapshot
     */
    @Transactional
    public DeliveryOutcome ingestDelivery(Provider provider, String deliveryId, String providerMatchId,
                                          Snapshot snapshot, Ball ball) {
        String matchId = resolveMatchId(provider, providerMatchId);
        Instant now = clock.instant();

        if (!deliveries.markProcessed(provider, deliveryId, now)) {
            return DeliveryOutcome.ofDuplicate();
        }
        return new DeliveryOutcome(false,
                applySnapshot(matchId, provider, snapshot, now),
                applyBall(matchId, provider, ball, now));
    }

    /**
     * Applies one polled snapshot. Polling the same body again is a no-op because the tuple is not strictly newer.
     */
    @Transactional
    public ApplyOutcome ingestPolledSnapshot(Provider provider, String providerMatchId, Snapshot snapshot) {
        String matchId = resolveMatchId(provider, providerMatchId);
        return applySnapshot(matchId, provider, snapshot, clock.instant());
    }

    /**
     * Applies a full polled commentary list in one transaction. Each ball is judged on its own revision, so an
     * unchanged list stores nothing, and a ball missing from a stale list is not removed.
     */
    @Transactional
    public BatchOutcome ingestPolledCommentary(Provider provider, String providerMatchId, List<Ball> balls) {
        String matchId = resolveMatchId(provider, providerMatchId);
        Instant now = clock.instant();
        int applied = 0;
        for (Ball ball : balls) {
            if (applyBall(matchId, provider, ball, now) == ApplyOutcome.APPLIED) {
                applied++;
            }
        }
        return new BatchOutcome(applied, balls.size() - applied);
    }

    public record BatchOutcome(int applied, int ignored) {
    }

    private String resolveMatchId(Provider provider, String providerMatchId) {
        return matches.resolveMatchId(provider, providerMatchId)
                .orElseThrow(() -> new UnknownProviderMatchException(provider, providerMatchId));
    }

    private ApplyOutcome applySnapshot(String matchId, Provider provider, Snapshot snapshot, Instant now) {
        if (snapshot == null) {
            return ApplyOutcome.ABSENT;
        }
        return snapshots.upsertIfNewer(matchId, provider, snapshot, now) ? ApplyOutcome.APPLIED : ApplyOutcome.IGNORED;
    }

    private ApplyOutcome applyBall(String matchId, Provider provider, Ball ball, Instant now) {
        if (ball == null) {
            return ApplyOutcome.ABSENT;
        }
        return commentary.upsertIfNewerRevision(matchId, provider, ball, now)
                ? ApplyOutcome.APPLIED : ApplyOutcome.IGNORED;
    }
}
