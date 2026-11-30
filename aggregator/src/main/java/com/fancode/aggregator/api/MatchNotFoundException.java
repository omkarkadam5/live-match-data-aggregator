package com.fancode.aggregator.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class MatchNotFoundException extends ResponseStatusException {

    public MatchNotFoundException(String matchId) {
        super(HttpStatus.NOT_FOUND, "Unknown match: " + matchId);
    }
}
