package com.fancode.aggregator.ingest;

import com.fancode.aggregator.domain.Provider;

public class UnknownProviderMatchException extends RuntimeException {

    public UnknownProviderMatchException(Provider provider, String providerMatchId) {
        super("No match is mapped to " + provider.id() + " match id '" + providerMatchId + "'");
    }
}
