package com.fancode.aggregator.store;

import com.fancode.aggregator.domain.MatchStatus;
import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public class SnapshotRepository {

    private final JdbcTemplate jdbc;

    public SnapshotRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores the snapshot if there is none yet for (match, provider), or if its (sequence, revision) is strictly
     * newer than the stored one. The comparison happens inside one SQL statement, so concurrent writers cannot
     * interleave between "read the current version" and "write the new one".
     *
     * @return true if the row was inserted or replaced; false if the stored snapshot was equal or newer
     */
    public boolean upsertIfNewer(String matchId, Provider provider, Snapshot s, Instant now) {
        int rows = jdbc.update("""
                        INSERT INTO snapshots
                            (match_id, provider, sequence, revision, status, innings, runs, wickets, overs,
                             source_time, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (match_id, provider) DO UPDATE SET
                            sequence    = excluded.sequence,
                            revision    = excluded.revision,
                            status      = excluded.status,
                            innings     = excluded.innings,
                            runs        = excluded.runs,
                            wickets     = excluded.wickets,
                            overs       = excluded.overs,
                            source_time = excluded.source_time,
                            updated_at  = excluded.updated_at
                        WHERE (excluded.sequence, excluded.revision) > (snapshots.sequence, snapshots.revision)
                        """,
                matchId, provider.id(), s.sequence(), s.revision(), s.status().value(), s.innings(), s.runs(),
                s.wickets(), s.overs(), Timestamps.toDb(s.sourceTime()), Timestamps.toDb(now));
        return rows > 0;
    }

    public Optional<StoredSnapshot> find(String matchId, Provider provider) {
        return jdbc.query("""
                        SELECT sequence, revision, status, innings, runs, wickets, overs, source_time, updated_at
                        FROM snapshots WHERE match_id = ? AND provider = ?
                        """,
                (rs, i) -> new StoredSnapshot(
                        provider,
                        new Snapshot(
                                rs.getLong("sequence"),
                                rs.getInt("revision"),
                                MatchStatus.fromValue(rs.getString("status")),
                                rs.getInt("innings"),
                                rs.getInt("runs"),
                                rs.getInt("wickets"),
                                rs.getString("overs"),
                                Timestamps.fromDb(rs.getString("source_time"))),
                        Timestamps.fromDb(rs.getString("updated_at"))),
                matchId, provider.id()).stream().findFirst();
    }
}
