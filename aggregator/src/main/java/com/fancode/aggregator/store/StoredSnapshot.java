package com.fancode.aggregator.store;

import com.fancode.aggregator.domain.Provider;
import com.fancode.aggregator.domain.Snapshot;

import java.time.Instant;

public record StoredSnapshot(Provider provider, Snapshot snapshot, Instant updatedAt) {
}
