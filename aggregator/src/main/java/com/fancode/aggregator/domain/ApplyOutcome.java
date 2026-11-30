package com.fancode.aggregator.domain;

/** What happened to one part (snapshot or ball) of an incoming update. */
public enum ApplyOutcome {
    /** Stored: it was the first, or strictly newer than what we had. */
    APPLIED,
    /** Not stored: equal to or older than what we already had. */
    IGNORED,
    /** The update did not contain this part. */
    ABSENT
}
