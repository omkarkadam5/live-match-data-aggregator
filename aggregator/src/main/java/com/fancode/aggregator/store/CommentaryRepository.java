package com.fancode.aggregator.store;

import com.fancode.aggregator.domain.Ball;
import com.fancode.aggregator.domain.Provider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public class CommentaryRepository {

    private final JdbcTemplate jdbc;

    public CommentaryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts the ball if its ballId is new for (match, provider), or replaces it if the revision is strictly
     * higher. An equal or lower revision changes nothing, so re-polling an unchanged list never duplicates
     * or rewrites a ball.
     *
     * @return true if the row was inserted or replaced
     */
    public boolean upsertIfNewerRevision(String matchId, Provider provider, Ball b, Instant now) {
        int rows = jdbc.update("""
                        INSERT INTO commentary
                            (match_id, provider, ball_id, sequence, revision, innings, over_number, ball_number,
                             text, source_time, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (match_id, provider, ball_id) DO UPDATE SET
                            sequence    = excluded.sequence,
                            revision    = excluded.revision,
                            innings     = excluded.innings,
                            over_number = excluded.over_number,
                            ball_number = excluded.ball_number,
                            text        = excluded.text,
                            source_time = excluded.source_time,
                            updated_at  = excluded.updated_at
                        WHERE excluded.revision > commentary.revision
                        """,
                matchId, provider.id(), b.ballId(), b.sequence(), b.revision(), b.innings(), b.over(), b.ball(),
                b.text(), Timestamps.toDb(b.sourceTime()), Timestamps.toDb(now));
        return rows > 0;
    }

    /** All balls for (match, provider) in display order: by sequence, ballId as a stable tie-break. */
    public List<Ball> findInDisplayOrder(String matchId, Provider provider) {
        return jdbc.query("""
                        SELECT ball_id, sequence, revision, innings, over_number, ball_number, text, source_time
                        FROM commentary WHERE match_id = ? AND provider = ?
                        ORDER BY sequence, ball_id
                        """,
                (rs, i) -> new Ball(
                        rs.getString("ball_id"),
                        rs.getLong("sequence"),
                        rs.getInt("revision"),
                        rs.getInt("innings"),
                        rs.getInt("over_number"),
                        rs.getInt("ball_number"),
                        rs.getString("text"),
                        Timestamps.fromDb(rs.getString("source_time"))),
                matchId, provider.id());
    }

    public boolean exists(String matchId, Provider provider) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM commentary WHERE match_id = ? AND provider = ?)",
                Boolean.class, matchId, provider.id());
        return Boolean.TRUE.equals(exists);
    }
}
