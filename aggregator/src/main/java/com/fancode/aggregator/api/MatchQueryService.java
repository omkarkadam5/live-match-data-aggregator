package com.fancode.aggregator.api;

import com.fancode.aggregator.api.ApiViews.CommentaryItem;
import com.fancode.aggregator.api.ApiViews.CommentaryView;
import com.fancode.aggregator.api.ApiViews.MatchView;
import com.fancode.aggregator.api.ApiViews.ScoreSummary;
import com.fancode.aggregator.api.ApiViews.ScoreView;
import com.fancode.aggregator.config.AggregatorProperties;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;
import com.fancode.aggregator.store.CommentaryRepository;
import com.fancode.aggregator.store.MatchRecord;
import com.fancode.aggregator.store.MatchRepository;
import com.fancode.aggregator.store.SnapshotRepository;
import com.fancode.aggregator.store.StoredSnapshot;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Builds the single client view of a match from what the providers have sent.
 *
 * <p>Precedence rule: the view comes from the first provider in {@code aggregator.provider-precedence} that has
 * any stored data (a snapshot or a ball) for the match. Score and commentary always come from that same provider,
 * because sequence numbers and ball ids are not comparable across providers. Once the primary provider has sent
 * anything it is always used; while it is failing, its last good stored data is served.
 */
@Service
public class MatchQueryService {

    private final List<Provider> precedence;
    private final MatchRepository matches;
    private final SnapshotRepository snapshots;
    private final CommentaryRepository commentary;

    public MatchQueryService(AggregatorProperties properties, MatchRepository matches,
                             SnapshotRepository snapshots, CommentaryRepository commentary) {
        this.precedence = List.copyOf(properties.providerPrecedence());
        this.matches = matches;
        this.snapshots = snapshots;
        this.commentary = commentary;
    }

    public List<MatchView> listMatches() {
        return matches.findAll().stream().map(this::toMatchView).toList();
    }

    public MatchView getMatch(String matchId) {
        return toMatchView(requireMatch(matchId));
    }

    public ScoreView getScore(String matchId) {
        requireMatch(matchId);
        Optional<Provider> source = sourceProvider(matchId);
        Optional<StoredSnapshot> stored = source.flatMap(p -> snapshots.find(matchId, p));
        String sourceId = source.map(Provider::id).orElse(null);
        if (stored.isEmpty()) {
            return new ScoreView(matchId, null, null, null, null, null, sourceId, null, null);
        }
        Snapshot s = stored.get().snapshot();
        return new ScoreView(matchId, s.status(), s.innings(), s.runs(), s.wickets(), s.overs(), sourceId,
                s.sourceTime(), stored.get().updatedAt());
    }

    public CommentaryView getCommentary(String matchId) {
        requireMatch(matchId);
        Optional<Provider> source = sourceProvider(matchId);
        List<CommentaryItem> items = source
                .map(p -> commentary.findInDisplayOrder(matchId, p).stream().map(CommentaryItem::from).toList())
                .orElse(List.of());
        return new CommentaryView(matchId, source.map(Provider::id).orElse(null), items);
    }

    private MatchView toMatchView(MatchRecord match) {
        Optional<Provider> source = sourceProvider(match.matchId());
        Optional<StoredSnapshot> stored = source.flatMap(p -> snapshots.find(match.matchId(), p));
        String sourceId = source.map(Provider::id).orElse(null);
        if (stored.isEmpty()) {
            return new MatchView(match.matchId(), match.name(), null, null, sourceId, null, null);
        }
        Snapshot s = stored.get().snapshot();
        return new MatchView(match.matchId(), match.name(), s.status(),
                new ScoreSummary(s.innings(), s.runs(), s.wickets(), s.overs()),
                sourceId, s.sourceTime(), stored.get().updatedAt());
    }

    private MatchRecord requireMatch(String matchId) {
        return matches.findById(matchId).orElseThrow(() -> new MatchNotFoundException(matchId));
    }

    /** The first provider in precedence order that has any stored data for the match. */
    Optional<Provider> sourceProvider(String matchId) {
        return precedence.stream()
                .filter(p -> snapshots.find(matchId, p).isPresent() || commentary.exists(matchId, p))
                .findFirst();
    }
}
