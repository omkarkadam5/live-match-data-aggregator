# Live Match Data Aggregator

This backend ingests one live cricket match from two providers and serves a single client view of it:

- **Provider A** pushes webhooks.
- **Provider B** is polled over HTTP.

Both providers retry, repeat, reorder, delay and correct their data. The aggregator stores everything durably in
SQLite and applies strict ordering, revision and duplicate rules.

Design decisions and limits are in [DESIGN.md](DESIGN.md).

| Module | What it is | Port |
|---|---|---|
| `aggregator` | Spring Boot service: webhook receiver, Provider B poller, SQLite store, client API | 8080 |
| `mock-provider-b` | Mock polling provider serving a scripted, evolving match | 8081 |
| `mock-provider-a` | Mock push provider: a CLI that replays a scripted scenario of webhooks, then exits | n/a |

## Requirements

One of these two:

- **Docker** with Compose v2 (`docker compose version`). Nothing else is needed.
- **JDK 21** (`java -version`). The Maven wrapper (`./mvnw`) downloads Maven, and SQLite is embedded.

Ports 8080 and 8081 must be free.

## Quick start with Docker

Run every command from the repository root.

```bash
docker build --target test .        # run all 39 tests inside Docker (the build fails if any test fails)
docker compose up --build -d        # start mock Provider B (8081) and the aggregator (8080)
```

Provider B advances one scripted step every 3 seconds, and the aggregator polls it every 2 seconds. Watch the
match evolve. `source` is `provider-b` because Provider A has sent nothing yet:

```bash
curl -s localhost:8080/matches/match-1001/score
curl -s localhost:8080/matches/match-1001/commentary
```

Replay Provider A's webhooks: 15 deliveries, one per second. It prints how the aggregator handled each one, then
exits:

```bash
docker compose run --rm mock-provider-a
```

The view switches to `source: provider-a`. The final state is `completed`, innings 2, `9/0` in `0.2` overs, with
8 balls.

```bash
docker compose restart aggregator   # restart check: the same score and commentary are served afterwards
docker compose logs -f aggregator   # poll and webhook logs
docker compose down -v              # stop everything and delete the database volume
```

To replay the assignment's worked example table instead, against a fresh database with polling off:

```bash
docker compose down -v
PROVIDER_B_POLLING=false docker compose up -d
docker compose run --rm mock-provider-a --mock-a.scenario=worked-example --mock-a.delay=0s
curl -s localhost:8080/matches/match-1001/commentary
```

## Build and test without Docker

```bash
./mvnw test                      # all tests, all modules
./mvnw -DskipTests package       # builds the three jars under */target/
```

## Run without Docker

Run every command from the repository root, after `./mvnw -DskipTests package`.

**Terminal 1: Mock Provider B.** It advances one scripted step every 3 seconds (16 steps).

```bash
java -jar mock-provider-b/target/mock-provider-b-0.1.0.jar
```

**Terminal 2: the aggregator.** It polls Provider B every 2 seconds and stores data in `./data/aggregator.db`.

```bash
java -jar aggregator/target/aggregator-0.1.0.jar
```

Watch the match evolve from Provider B. `source` is `provider-b` because Provider A has sent nothing yet:

```bash
curl -s localhost:8080/matches/match-1001/score
curl -s localhost:8080/matches/match-1001/commentary
```

**Terminal 3: Mock Provider A.** It POSTs 15 scripted deliveries, one per second, and prints how the aggregator
handled each one.

```bash
java -jar mock-provider-a/target/mock-provider-a-0.1.0.jar
```

Provider A is the configured primary, so once it has sent data the client view switches to `source:
provider-a`. The final state is `completed`, innings 2, `9/0` in `0.2` overs, 8 balls in sequence order.

**Restart check:** stop the aggregator (Ctrl-C), start it again with the same command, and the same score and
commentary are served.

**Start over:** stop the aggregator and delete `./data/`.

### Options

| Component | Setting | Default |
|---|---|---|
| aggregator | `AGGREGATOR_DB_PATH` | `./data/aggregator.db` (relative to the folder you start it from) |
| aggregator | `PROVIDER_B_URL` | `http://localhost:8081` |
| aggregator | `PROVIDER_B_POLLING` (`true`/`false`) | `true` |
| aggregator | `--aggregator.provider-b.poll-interval=500ms` | `2s` |
| mock B | `MOCK_B_AUTO_ADVANCE` (`0s` = manual stepping only) | `3s` |
| mock A | `MOCK_A_TARGET_URL` or `--mock-a.target-url=…` | `http://localhost:8080/webhooks/provider-a` |
| mock A | `--mock-a.scenario=` `match`, `worked-example`, or a path to a `.json` file | `match` |
| mock A | `--mock-a.delay=200ms` (pause between deliveries) | `1s` |

For example, to replay the assignment's worked example table quickly against a fresh database:

```bash
AGGREGATOR_DB_PATH=./data/demo.db PROVIDER_B_POLLING=false java -jar aggregator/target/aggregator-0.1.0.jar
java -jar mock-provider-a/target/mock-provider-a-0.1.0.jar --mock-a.scenario=worked-example --mock-a.delay=0s
```

## Client API (aggregator, port 8080)

The client-facing match id is `match-1001`. It maps to `a-match-1001` (Provider A) and `b-match-1001`
(Provider B) in `aggregator/src/main/resources/application.yml`.

| Endpoint | Returns |
|---|---|
| `GET /matches` | All known matches, each with status and a summary score once one exists |
| `GET /matches/{id}` | One match: status, score, source provider, timestamps |
| `GET /matches/{id}/score` | Status, innings, runs, wickets, overs (fields are `null` until the first snapshot) |
| `GET /matches/{id}/commentary` | One entry per logical ball, ordered by `sequence`, at its newest revision (empty list until the first ball) |

An unknown match id returns `404`, with an RFC 9457 problem body.

Every response carries `source`, the provider the view comes from. `providerTime` and `occurredAt` are the
provider's own timestamps. `updatedAt` is when the aggregator applied the snapshot.

```bash
curl -s localhost:8080/matches
```
```json
[{"matchId":"match-1001","name":"Mumbai Strikers vs Chennai Kings","status":"live",
  "score":{"innings":1,"runs":10,"wickets":1,"overs":"1.1"},"source":"provider-a",
  "providerTime":"2026-10-22T14:01:30Z","updatedAt":"2026-11-30T08:04:39.016349Z"}]
```

```bash
curl -s localhost:8080/matches/match-1001
```
```json
{"matchId":"match-1001","name":"Mumbai Strikers vs Chennai Kings","status":"live",
 "score":{"innings":1,"runs":10,"wickets":1,"overs":"1.1"},"source":"provider-a",
 "providerTime":"2026-10-22T14:01:30Z","updatedAt":"2026-11-30T08:04:39.016349Z"}
```

```bash
curl -s localhost:8080/matches/match-1001/score
```
```json
{"matchId":"match-1001","status":"live","innings":1,"runs":10,"wickets":1,"overs":"1.1",
 "source":"provider-a","providerTime":"2026-10-22T14:01:30Z","updatedAt":"2026-11-30T08:04:39.016349Z"}
```

```bash
curl -s localhost:8080/matches/match-1001/commentary
```
```json
{"matchId":"match-1001","source":"provider-a","items":[
  {"ballId":"b1","sequence":1,"revision":1,"innings":1,"over":0,"ball":4,"text":"four","occurredAt":"2026-10-22T14:00:00Z"},
  {"ballId":"b2","sequence":2,"revision":2,"innings":1,"over":0,"ball":5,"text":"out, review stays out","occurredAt":"2026-10-22T14:02:00Z"},
  {"ballId":"b3","sequence":3,"revision":1,"innings":1,"over":0,"ball":6,"text":"Driven for four.","occurredAt":"2026-10-22T14:01:00Z"},
  {"ballId":"b4","sequence":4,"revision":1,"innings":1,"over":1,"ball":1,"text":"Pulled for six.","occurredAt":"2026-10-22T14:01:30Z"}]}
```

```bash
curl -s localhost:8080/matches/nope
```
```json
{"detail":"Unknown match: nope","instance":"/matches/nope","status":404,"title":"Not Found"}
```

## Webhook (Provider A → aggregator)

`POST /webhooks/provider-a` takes the payload described in the assignment. Either `snapshot` or `commentary` may
be left out.

```bash
curl -s -X POST localhost:8080/webhooks/provider-a -H 'Content-Type: application/json' -d '{
  "provider": "provider-a", "deliveryId": "d-1042", "occurredAt": "2026-10-22T14:03:11.000Z",
  "providerMatchId": "a-match-1001",
  "snapshot": {"sequence": 42, "revision": 1, "status": "live", "innings": 1, "runs": 98, "wickets": 2, "overs": "12.4"},
  "commentary": {"ballId": "inn1-12.4", "sequence": 42, "revision": 1, "innings": 1, "over": 12, "ball": 4,
                 "text": "Full and straight, driven to long-on for four."}}'
```
```json
{"deliveryId":"d-1042","result":"processed","snapshot":"applied","commentary":"applied"}
```

| Status | Meaning |
|---|---|
| `200` | Durably processed (`"result":"processed"`) or already processed earlier (`"duplicate"`). Don't retry. |
| `400` | Malformed payload. Retrying the same body won't help. |
| `422` | Unknown `providerMatchId`. Nothing stored. |
| `5xx` / no response | Not known to be processed. Retry with the same `deliveryId`; that is safe. |

In a `200` body, `snapshot` and `commentary` are each `applied`, `ignored` (equal or older version) or `absent`.
They are for debugging. The full contract, including what happens on a crash around the acknowledgement, is in
[DESIGN.md](DESIGN.md#webhook-response-contract).

## Mock Provider B (port 8081)

Provider endpoints:

```bash
curl -s localhost:8081/provider/matches/b-match-1001/score
curl -s localhost:8081/provider/matches/b-match-1001/commentary
```

The match is scripted in
[match-script.json](mock-provider-b/src/main/resources/match-script.json). It includes an unchanged response
(step 4), a 503 outage (steps 6–7), a stale replica serving an older tuple with a fresh `asOf` (step 9), a
commentary correction (step 10) and a score correction (step 11).

The control endpoints are not part of the provider API. They let you step through the script by hand:

```bash
curl -s localhost:8081/control                   # current step and the list of all steps
curl -s -X POST localhost:8081/control/advance   # next step
curl -s -X POST localhost:8081/control/steps/6   # jump to a step (6 = outage)
curl -s -X POST localhost:8081/control/reset     # back to step 0
```

To step only by hand, start it with `MOCK_B_AUTO_ADVANCE=0s`.

## Mock Provider A scenarios

The scenarios are in `mock-provider-a/src/main/resources/scenarios/`. Deliveries are sent in file order, which
is how out-of-order and delayed arrival are scripted. Each delivery has a `note` explaining what it
demonstrates.

- `match` (the default) covers ordered delivery, two repeated `deliveryId`s, out-of-order commentary, a delayed
  older snapshot, a commentary correction and a score correction.
- `worked-example` is the assignment's worked push example table, step by step.

A delivery that gets a `5xx` or no response is retried with the same body, up to `--mock-a.max-attempts` times
(default 5). A `4xx` is not retried. The CLI exits with code 1 if any delivery failed.

## Key design decisions

Each one is explained in more detail in [DESIGN.md](DESIGN.md).

- **Java 21, Spring Boot, SQLite through `JdbcTemplate`.** SQLite is a single embedded file, so there is nothing
  to install and restarting is just reopening the file. It still has real ACID transactions. The SQL is also
  valid PostgreSQL, which is what I would use in production.
- **Each rule is one conditional SQL statement**, not read-compare-write in Java, so concurrent updates can't
  race:
  - A snapshot is upserted `WHERE (sequence, revision) > stored`.
  - A ball is upserted `WHERE revision > stored`.
  - A delivery is recorded with `ON CONFLICT DO NOTHING`.
- **One transaction per webhook delivery.** The `deliveryId`, the snapshot and the ball commit together, and the
  `200` is sent only after the commit. A retry after a crash is therefore either processed fresh or answered
  `duplicate`: at-least-once delivery, effectively-once processing.
- **Snapshot and ball are judged independently.** A stale snapshot is ignored, but the new ball in the same
  delivery is still stored.
- **Timestamps never decide anything.** `occurredAt`/`asOf` are stored for display only. The order comes from
  `(sequence, revision)` within one provider.
- **Both providers are stored side by side, and the client view is chosen at read time.** The view comes from
  the first provider in `aggregator.provider-precedence` (A, then B) that has data. Score and commentary always
  come from the **same** provider, because sequences and ball ids can't be compared across providers. Every
  response says which provider it came from (`source`).
- **Provider B errors change nothing.** A 5xx, a timeout or a malformed body is logged and the last good state
  stays. The poller never stops.
- **Not built, discussed in DESIGN.md:** automatic failover, a `raw_events` audit log, caching, and scaling to
  many matches and instances.

## Assumptions

- **One process, one database file.** Correctness would hold for several processes sharing one file, because
  SQLite locks it. Running several instances on separate machines is out of scope.
- **One match is configured** (`match-1001`). Adding a match is a config entry in `application.yml`; nothing in
  the code is single-match.
- **Scores are taken as stated by the provider.** `overs` is an opaque string that is never parsed, and no
  cricket rules are validated (only that the numbers are non-negative).
- **A snapshot's `status` is the match status.** There is no separate status feed.
- **Commentary is ordered by `sequence`**, with `ballId` breaking ties. Gaps are allowed, and a stale commentary
  list never deletes a ball we already have.
- **A rejected webhook (`400`/`422`) is not recorded as processed**, so a corrected resend with the same
  `deliveryId` is accepted.
- **`GET /matches/{id}/score` returns `200` with null fields before the first snapshot**, because the match
  exists.

## Tests

`./mvnw test` (or `docker build --target test .`) runs 39 tests. Here is where each required case is covered:

| Required case | Test |
|---|---|
| Ordered ingestion | `PushIngestionTest.orderedIngestion` |
| Duplicate push delivery | `PushIngestionTest.duplicateDeliveryLeavesStateUnchanged` |
| Older snapshot after a newer one, with the late ball still in sequence order | `PushIngestionTest.olderSnapshotAfterNewerKeepsNewerScoreAndStillStoresLateBallInSequenceOrder` |
| Commentary correction | `PushIngestionTest.commentaryCorrectionReplacesTextAndKeepsOneEntryPerBall` |
| Repeated identical polls | `PollIngestionTest.repeatedIdenticalPollsDoNotDuplicateBalls` |
| Stale poll | `PollIngestionTest.stalePollWithRecentTimestampLosesToNewerStoredTuple` |
| Provider error leaves the last good state | `PollIngestionTest.providerErrorLeavesLastGoodStateInPlace` |
| Restart against the same database | `RestartTest` (stops the whole app and starts a new one on the same file) |

Also covered:

- **The worked example table**: `PushIngestionTest.readmeWorkedExample`, and `ScenarioReplayTest`, which
  replays mock A's real scenario files.
- **Snapshot corrections and tuple ordering.**
- **Concurrent updates and concurrent retries**: `ConcurrentIngestionTest`.
- **Precedence between providers.**
- **Invalid payloads and responses.**
- **The read API.**
- **Both mocks' deterministic scenarios**: `MockProviderBTest`, `ScenarioCoverageTest`, `WebhookSenderTest`.

The poll tests use a small real HTTP server in place of Provider B, so the real HTTP client, the timeouts and
the JSON parsing are all exercised.

## Project layout

```
aggregator/src/main/java/com/fancode/aggregator/
  config/        properties, SQLite data source, match catalog seeding
  domain/        internal model: Snapshot, Ball, Provider, MatchStatus
  ingest/        IngestionService: every ordering, revision and duplicate rule
  ingest/push/   Provider A webhook controller and payload
  ingest/poll/   Provider B client, poller, scheduler
  store/         JdbcTemplate repositories (conditional upserts)
  api/           client API and the precedence rule
aggregator/src/main/resources/schema.sql   database schema
mock-provider-a/   scenario files + CLI sender
mock-provider-b/   match script + provider and control endpoints
Dockerfile         one build stage, a test stage, and one runtime image per component
docker-compose.yml mock B + aggregator (with a database volume); mock A on demand
```
