package com.fancode.aggregator.domain;

import java.util.Arrays;
import java.util.Optional;

/** The data providers we ingest from. {@link #id()} is the value used in payloads, config and the database. */
public enum Provider {
    PROVIDER_A("provider-a"),
    PROVIDER_B("provider-b");

    private final String id;

    Provider(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<Provider> fromId(String id) {
        return Arrays.stream(values()).filter(p -> p.id.equals(id)).findFirst();
    }
}
