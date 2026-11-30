-- Applied on every startup. Every statement is idempotent so restarts keep existing data.

-- Client-facing matches. Seeded from configuration at startup.
CREATE TABLE IF NOT EXISTS matches (
    match_id TEXT PRIMARY KEY,
    name     TEXT NOT NULL
);

-- Maps each provider's own match id to our client-facing match id.
CREATE TABLE IF NOT EXISTS provider_matches (
    provider          TEXT NOT NULL,
    provider_match_id TEXT NOT NULL,
    match_id          TEXT NOT NULL REFERENCES matches (match_id),
    PRIMARY KEY (provider, provider_match_id)
);

-- Latest applied score snapshot, one row per (match, provider).
-- Replaced only when (sequence, revision) is strictly newer than the stored tuple.
CREATE TABLE IF NOT EXISTS snapshots (
    match_id    TEXT    NOT NULL REFERENCES matches (match_id),
    provider    TEXT    NOT NULL,
    sequence    INTEGER NOT NULL,
    revision    INTEGER NOT NULL,
    status      TEXT    NOT NULL,
    innings     INTEGER NOT NULL,
    runs        INTEGER NOT NULL,
    wickets     INTEGER NOT NULL,
    overs       TEXT    NOT NULL,           -- opaque provider string, never parsed
    source_time TEXT,                       -- provider's occurredAt / asOf (informational only)
    updated_at  TEXT    NOT NULL,           -- when we applied it
    PRIMARY KEY (match_id, provider)
);

-- One row per logical ball per provider. A higher revision replaces the row.
-- "over" is an SQL keyword in SQLite (window functions), hence over_number / ball_number.
CREATE TABLE IF NOT EXISTS commentary (
    match_id    TEXT    NOT NULL REFERENCES matches (match_id),
    provider    TEXT    NOT NULL,
    ball_id     TEXT    NOT NULL,
    sequence    INTEGER NOT NULL,
    revision    INTEGER NOT NULL,
    innings     INTEGER NOT NULL,
    over_number INTEGER NOT NULL,
    ball_number INTEGER NOT NULL,
    text        TEXT    NOT NULL,
    source_time TEXT,
    updated_at  TEXT    NOT NULL,
    PRIMARY KEY (match_id, provider, ball_id)
);

CREATE INDEX IF NOT EXISTS idx_commentary_display_order
    ON commentary (match_id, provider, sequence);

-- Webhook deliveries already processed. Inserted in the same transaction as the state change,
-- so a delivery is either fully processed and recorded, or neither.
CREATE TABLE IF NOT EXISTS processed_deliveries (
    provider     TEXT NOT NULL,
    delivery_id  TEXT NOT NULL,
    processed_at TEXT NOT NULL,
    PRIMARY KEY (provider, delivery_id)
);
