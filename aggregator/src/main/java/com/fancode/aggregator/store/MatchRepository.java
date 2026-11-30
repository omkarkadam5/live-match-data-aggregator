package com.fancode.aggregator.store;

import com.fancode.aggregator.domain.Provider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class MatchRepository {

    private final JdbcTemplate jdbc;

    public MatchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void upsertMatch(String matchId, String name) {
        jdbc.update("""
                INSERT INTO matches (match_id, name) VALUES (?, ?)
                ON CONFLICT (match_id) DO UPDATE SET name = excluded.name
                """, matchId, name);
    }

    public void upsertProviderMapping(Provider provider, String providerMatchId, String matchId) {
        jdbc.update("""
                INSERT INTO provider_matches (provider, provider_match_id, match_id) VALUES (?, ?, ?)
                ON CONFLICT (provider, provider_match_id) DO UPDATE SET match_id = excluded.match_id
                """, provider.id(), providerMatchId, matchId);
    }

    public List<MatchRecord> findAll() {
        return jdbc.query("SELECT match_id, name FROM matches ORDER BY match_id",
                (rs, i) -> new MatchRecord(rs.getString("match_id"), rs.getString("name")));
    }

    public Optional<MatchRecord> findById(String matchId) {
        return jdbc.query("SELECT match_id, name FROM matches WHERE match_id = ?",
                        (rs, i) -> new MatchRecord(rs.getString("match_id"), rs.getString("name")), matchId)
                .stream().findFirst();
    }

    /** Our client-facing match id for a provider's match id, if we know it. */
    public Optional<String> resolveMatchId(Provider provider, String providerMatchId) {
        return jdbc.queryForList("""
                        SELECT match_id FROM provider_matches WHERE provider = ? AND provider_match_id = ?
                        """, String.class, provider.id(), providerMatchId)
                .stream().findFirst();
    }

    /** The provider's match id for one of our matches, if it is mapped. */
    public Optional<String> providerMatchId(Provider provider, String matchId) {
        return jdbc.queryForList("""
                        SELECT provider_match_id FROM provider_matches WHERE provider = ? AND match_id = ?
                        """, String.class, provider.id(), matchId)
                .stream().findFirst();
    }
}
