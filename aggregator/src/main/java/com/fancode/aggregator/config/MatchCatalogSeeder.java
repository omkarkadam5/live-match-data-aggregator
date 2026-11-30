package com.fancode.aggregator.config;

import com.fancode.aggregator.store.MatchRepository;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Writes the configured matches and provider id mappings into the database at startup.
 * Configuration is the source of truth; the tables let snapshots and commentary reference a match.
 * Runs before the web server accepts requests.
 */
@Component
public class MatchCatalogSeeder implements InitializingBean {

    private final AggregatorProperties properties;
    private final MatchRepository matches;

    public MatchCatalogSeeder(AggregatorProperties properties, MatchRepository matches) {
        this.properties = properties;
        this.matches = matches;
    }

    @Override
    public void afterPropertiesSet() {
        for (AggregatorProperties.MatchConfig match : properties.matches()) {
            matches.upsertMatch(match.id(), match.name());
            match.providerMatchIds().forEach((provider, providerMatchId) ->
                    matches.upsertProviderMapping(provider, providerMatchId, match.id()));
        }
    }
}
