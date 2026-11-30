# Design

One Spring Boot process (the aggregator) ingests one cricket match from a push provider (A, webhooks) and a poll
provider (B, HTTP), stores both in SQLite, and serves one client view. Two mock providers are separate processes.

```
Mock A (CLI) ──POST /webhooks/provider-a──► ProviderAWebhookController ─┐
                                                                         ├─► IngestionService ──► SQLite
Mock B (HTTP) ◄──GET /provider/matches/…──── ProviderBPoller (every 2s) ─┘         │
                                                                                    ▼
Clients ─────────────GET /matches/…──────────────────────────► MatchQueryService (precedence)
```

Both ingestion paths convert their payloads to the same internal `Snapshot` and `Ball` records and call
`IngestionService`. Every ordering, revision and duplicate rule lives there and in the SQL it runs.

## Database choice

**SQLite** (a single file, through `sqlite-jdbc`), accessed with `JdbcTemplate`.

- A reviewer runs it with nothing to install, and the restart requirement is simply "reopen the same file".
- It has real ACID transactions. With `synchronous=FULL` (the default), a committed transaction survives a
  process crash, which the webhook acknowledgement relies on.
- `JdbcTemplate` rather than JPA: each rule is one visible SQL statement instead of an entity being loaded,
  compared in Java and saved, which is where races come from.
- Settings ([DataSourceConfig](aggregator/src/main/java/com/fancode/aggregator/config/DataSourceConfig.java)):
  WAL mode (readers and the writer don't block each other), `busy_timeout=10s`, and `BEGIN IMMEDIATE`
  transactions.

The SQL (`INSERT … ON CONFLICT … DO UPDATE … WHERE`, row-value comparison) is also valid PostgreSQL, which is
what I would use in production.

## Data model

| Table | Key | Holds |
|---|---|---|
| `matches` | `match_id` | Client-facing matches (`match-1001`), seeded from `application.yml` |
| `provider_matches` | `(provider, provider_match_id)` | `a-match-1001` and `b-match-1001` → `match-1001` |
| `snapshots` | `(match_id, provider)` | The latest applied snapshot from each provider: tuple, status, score, `overs` as an opaque string, provider time, applied time |
| `commentary` | `(match_id, provider, ball_id)` | One row per logical ball per provider, at its highest revision; indexed by `(match_id, provider, sequence)` |
| `processed_deliveries` | `(provider, delivery_id)` | Webhook deliveries already processed |

Both providers' data is stored side by side, and choosing which one to show is a read-time decision. Only
current state is kept, not history. A correction replaces the row, including its `sequence` if the provider
changed it.

### Raw event log (audit and debugging)

A `raw_events` table can be maintained alongside the current-state tables. It is append-only, with one row
for every payload received from any provider: each webhook delivery and each poll response, whether or not
it was applied. Suggested columns: `id`, `provider`, `provider_match_id`, `delivery_id` (push only),
`received_at`, `payload` (raw JSON), `outcome` (`applied`, `duplicate`, `stale`, `partially_applied`,
`rejected`).

- **Audit:** it answers "what did the provider actually send, and when?"
- **Debugging:** it shows why an update was ignored, for example a stale tuple, a duplicate `deliveryId`, or an
  equal revision.
- **Replay:** current state can be rebuilt by replaying the log through the same rules, for example after a
  normalization bug fix.

Trade-offs: the log grows without bound, and full-list poll responses are very repetitive, so it needs a
retention policy (a TTL, or storing only poll bodies that changed). It is write-only, so reads are
unaffected. It is not the source of truth: the rules are enforced by the current-state tables. It is not built
in this submission. It would be one extra insert in the existing ingestion transaction.

## Concurrency

Webhooks arrive on Tomcat's thread pool, and the poller runs on its own thread, so writes really are concurrent.

- **The rules are enforced in single conditional statements**, so no read-compare-write gap exists:
  - Snapshot: `ON CONFLICT (match_id, provider) DO UPDATE … WHERE (excluded.sequence, excluded.revision) > (snapshots.sequence, snapshots.revision)`
  - Ball: `… WHERE excluded.revision > commentary.revision`
  - Delivery: `INSERT … ON CONFLICT DO NOTHING`; zero rows changed means it is a duplicate.
- **One transaction per delivery** (and one per poll response). `BEGIN IMMEDIATE` takes the write lock up
  front, so two transactions can't deadlock upgrading from a read lock.
- `ConcurrentIngestionTest` runs 120 shuffled updates on 8 threads and 20 parallel retries of one `deliveryId`.

**Single-process assumption:** the rules would hold for several processes on one machine, because SQLite
locks the file. The deployment still assumes one process: the database is a local file, and a second
instance would also poll Provider B (harmless, since polls are idempotent, but wasted work).

## Idempotency

- **Push:** `(provider, deliveryId)` is inserted in the same transaction as the state change, so after a crash
  either both exist or neither does. A repeat is answered `200 {"result":"duplicate"}` without being
  re-applied, even if its body differs: the `deliveryId` identifies the message. The tuple and revision rules
  would also make an exact replay a no-op; the delivery table additionally protects against a retry whose body
  changed. A rejected payload (400/422) is not recorded, so a corrected resend with the same id is processed.
- **Poll:** there is no message id. Idempotency comes from the rules alone: an unchanged body has an equal tuple
  and equal revisions, so nothing is written. `asOf`/`occurredAt` are stored for display and never compared.

### Webhook response contract

| Response | Meaning | What the provider should do |
|---|---|---|
| `200` with `processed` or `duplicate` | Committed durably, or committed earlier | Stop |
| `400` | Malformed (bad JSON, missing field, unknown status, wrong `provider`) | Don't retry the same body |
| `422` | Unknown `providerMatchId` | Don't retry until the mapping exists |
| `5xx`, timeout, connection reset | Not known to be processed | Retry with the same `deliveryId` |

The `200` is written only after the commit. **If the process crashes before the commit**, nothing was stored
and the retry is processed normally. **If it crashes after the commit but before the response**, the retry
gets `duplicate`. Either way the result is at-least-once delivery with effectively-once processing. Mock A
implements this retry policy ([WebhookSender](mock-provider-a/src/main/java/com/fancode/mock/providera/WebhookSender.java)).

## Push path vs poll path

| | Push (A) | Poll (B) |
|---|---|---|
| Trigger | Provider decides when | Our fixed delay (2s); polls never overlap |
| Unit | One event: optional snapshot + optional single ball | Score and commentary from separate endpoints; full ball list each time |
| Dedup | `deliveryId` table, then the tuple/revision rules | Tuple/revision rules only |
| Partial outcome | Snapshot and ball judged independently (stale snapshot, new ball → ball stored) | Score and commentary succeed or fail independently |
| Failure | Provider retries on non-2xx | Log, store nothing, keep last good state, try next interval |
| Validation failure | 400 to the provider | Response discarded and logged |
| Latency | Immediate | Up to one poll interval |
| Missed data | Provider must retry | Self-healing: the next full response contains it |

A stale commentary list (missing a ball we already have) never deletes anything: absence is not a signal.

## Provider precedence and conflict handling

**Rule:** the client view comes from the first provider in `aggregator.provider-precedence` (A, then B) that
has **any** stored data for the match. Score and commentary always come from that **same** provider. Every
response includes `source`.

- Providers number sequences and name balls independently (ball `inn1-0.2` is sequence 71 at B and 2 at A),
  so neither tuples nor ball lists can be merged or compared across providers. A per-field mix would produce a
  score from one timeline and commentary from another.
- During a primary-provider error the primary's last good data keeps being served, which the assignment allows.
  B's newer data is stored but not shown.
- **Automatic failover (not implemented):** switch to B when A's last applied update is older than a threshold
  (for example 30s) while B is advancing and the match is `live`. Switch back only after A has been healthy for
  a while, to avoid flapping. The cost is that the commentary list switches wholesale, because ball identities
  differ. Mapping balls across providers (by `innings/over/ball`) would be needed for a seamless switch.

## Failure recovery

- **Aggregator crash or restart:** all state is in SQLite and served again on start (`RestartTest`). The schema
  script is idempotent. Undelivered webhooks are retried by the provider. The poller resumes, and because B
  returns full state it catches up on its first successful poll.
- **Provider B errors** (5xx, timeout, connection refused, malformed or mismatched body): nothing is written. The
  last good state stays available, and a warning is logged. The scheduler catches everything, because an
  exception escaping a `ScheduledExecutorService` task would silently cancel all future polls.
- **Provider A down:** nothing to do; stored data keeps being served.
- **Not handled:** a lost or corrupted database file (out of scope), and alerting on a stalled provider (only logs).

## Caching

None. Reads are primary-key and index lookups in a local SQLite file (sub-millisecond), and adding a cache would
add an invalidation problem without a measured need. At scale, the natural design is to cache the assembled view
per match: the write path knows exactly when something was applied (`ApplyOutcome.APPLIED`), so it can
invalidate or rebuild the cached JSON on change. Add an `ETag` and a short `max-age` (1–2s) so a CDN absorbs
read spikes. Live scores tolerate a second of staleness; they do not tolerate a regression, which a cache must
never serve (always replace with a strictly newer version).

## The first bottleneck

The read path. Each request runs several queries: the precedence check is 1–2 queries per provider, plus the
score query, plus the full commentary list. The commentary response also grows with the match (a T20 has ~240
balls and an ODI ~600), and the whole list is serialized on every request. Under heavy read traffic that, plus
SQLite's single writer competing with reads for one file, is what saturates first.

## Hundreds of concurrent live matches and heavy reads

- **Storage:** PostgreSQL. The same upserts work, with row-level locks per `(match, provider)`, so different
  matches never contend. Add cleanup of `processed_deliveries` after the provider's retry window.
- **Ingestion:** several stateless aggregator instances behind a load balancer for webhooks. To keep per-match
  work ordered and cheap, put events on a queue partitioned by match id (for example Kafka), one consumer per
  partition. Polling work is split across instances with per-match leases (or a scheduler service), so each
  match is polled by exactly one instance.
- **Reads:** a materialized per-match view (score + commentary JSON) rebuilt on each applied change and kept in
  Redis or memory. Commentary gets a cursor (`?afterSequence=` or "latest N") so clients fetch only new balls.
  A CDN does micro-caching.
- **Fan-out:** push changes to clients over SSE or WebSockets via pub/sub instead of having millions of clients
  poll the API.
- **Operations:** metrics for provider lag (`now - occurredAt/asOf`), poll failures, ignored-stale and
  duplicate counts, and per-match staleness, with alerts that also drive automatic failover.

## Assumptions

- One match is configured; adding a match is a config entry, and nothing in the code is single-match.
- `sequence`/`revision` are non-negative/positive integers. `runs`/`wickets` are non-negative; no cricket rules
  are validated, and `overs` is never parsed.
- A snapshot's own status is the match status. There is no separate status feed.
- Commentary display order is `sequence`, with `ballId` as a tie-break for equal sequences.
- `GET /matches/{id}/score` returns `200` with null fields before the first snapshot, because the match exists.
- Provider timestamps are shown to clients (`providerTime`, `occurredAt`) and never used for ordering.
