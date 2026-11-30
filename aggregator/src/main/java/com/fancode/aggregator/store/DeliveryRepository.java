package com.fancode.aggregator.store;

import com.fancode.aggregator.domain.Provider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public class DeliveryRepository {

    private final JdbcTemplate jdbc;

    public DeliveryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Records the delivery as processed.
     *
     * @return true if this is the first time we see (provider, deliveryId); false if it was already recorded
     */
    public boolean markProcessed(Provider provider, String deliveryId, Instant now) {
        int rows = jdbc.update("""
                INSERT INTO processed_deliveries (provider, delivery_id, processed_at) VALUES (?, ?, ?)
                ON CONFLICT (provider, delivery_id) DO NOTHING
                """, provider.id(), deliveryId, Timestamps.toDb(now));
        return rows > 0;
    }
}
