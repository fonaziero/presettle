# Architecture overview

Presettle is one Spring Boot application (a modular monolith, [ADR 0005](adr/0005-modular-monolith.md)),
a PostgreSQL database and an Angular dashboard served by nginx. The decisions behind each part are in
the [ADRs](adr/); this page shows how the parts fit together.

## Components

```mermaid
flowchart LR
    ps["Payment system<br/>(the institution's core or payment hub)"]
    analyst["Fraud analyst<br/>(browser)"]

    subgraph app["Presettle app (Spring Boot)"]
        ingestion["ingestion<br/>POST /v1/screenings<br/>pacs.008 parsing, API keys"]
        rules["rules<br/>rule engine, screening transaction"]
        review["review<br/>review queue, decisions, audit trail<br/>/api/reviews"]
        simulator["simulator<br/>(demo only)"]
    end

    dashboard["Dashboard<br/>Angular, served by nginx"]
    db[("PostgreSQL")]

    ps -- "pacs.008 XML + X-API-Key" --> ingestion
    simulator -- "synthetic pacs.008" --> ingestion
    ingestion -- "Payment" --> rules
    rules -- "ScreeningCompleted event" --> review
    analyst --> dashboard
    dashboard -- "/api (session cookie + CSRF)" --> review
    rules -- "screenings, rule_hits" --> db
    review -- "review_cases, audit_events" --> db
```

| Module | Owns | Depends on |
|---|---|---|
| `rules` | Domain types (`Payment`, `Account`, `Decision`), the rules, the screening transaction; tables `screenings`, `rule_hits` | nothing |
| `ingestion` | `POST /v1/screenings`, `pacs.008` parsing and validation, API key authentication | `rules` |
| `review` | Dashboard API, analyst login, review cases and audit trail; tables `review_cases`, `review_case_hits`, `audit_events` | `rules` (its event) |
| `simulator` | Synthetic traffic for the demo, off unless the `demo` profile is active | `ingestion` |

A module's `internal` package is private to it, and each module reads and writes only its own
tables ([ADR 0011](adr/0011-module-interaction-and-data-ownership.md)). `ModularityTests` fails the
build if a change breaks these rules.

## Screening a payment

One `POST /v1/screenings` is one database transaction. The decision is returned only after it commits,
so the payment system never acts on a decision that was not recorded.

```mermaid
sequenceDiagram
    autonumber
    participant PS as Payment system
    participant I as ingestion
    participant R as rules
    participant V as review
    participant DB as PostgreSQL

    PS->>I: POST /v1/screenings (pacs.008, X-API-Key)
    I->>I: check the API key hash
    I->>I: validate against the XSD, map to Payment
    I->>R: screen(payment)
    R->>DB: begin; lock the debtor account (advisory lock)
    R->>DB: history queries (velocity, new payee)
    R->>R: evaluate the rules, decision = most severe action
    R->>DB: insert screening and rule hits
    R->>V: ScreeningCompleted (same transaction)
    V->>DB: if REVIEW: insert review case + audit event
    R->>DB: commit (releases the lock)
    I-->>PS: 200 {decision, ruleHits}
```

Steps that matter for correctness:

- **The lock comes before the clock and the history** ([ADR 0004](adr/0004-velocity-state-in-postgres-with-advisory-locks.md)).
  Two parallel payments from the same account are screened one after the other, so the velocity
  rule cannot be beaten by sending payments at the same time. Payments from different accounts do
  not wait for each other.
- **Malformed messages never reach the rules** ([ADR 0010](adr/0010-pacs008-parsing-with-jaxb-and-xsd-validation.md)):
  they get a `400` with the reason. Messages with a DOCTYPE are rejected (XXE), and bodies over 1 MiB get a `413`.
- **A held payment is always in the queue.** The review case is written in the screening transaction,
  so it is committed with the screening or not at all.

## Reviewing a payment

The dashboard is a single-page app. nginx serves it and forwards `/api` to the app, so the browser
sees one origin. Analysts log in with a username and password configured on the server
([ADR 0006](adr/0006-dashboard-authentication.md)). The session is a cookie, and state-changing
requests carry a CSRF token (`XSRF-TOKEN` cookie, `X-XSRF-TOKEN` header).

An analyst approves or rejects a pending case with a required note. The update and its audit event
are one statement, and a case can be decided only once: a second decision gets a `409`.

## Security boundaries

| Entry point | Who | Authentication |
|---|---|---|
| `/v1/**` | Payment systems | API key in `X-API-Key`, stored as a SHA-256 hash ([ADR 0009](adr/0009-screening-api-authentication-with-api-keys.md)) |
| `/api/**` | Analysts, through the dashboard | Session cookie + CSRF token |
| `/actuator/health`, `/swagger-ui.html`, `/v3/api-docs`, `/samples/**` | Anyone | None |
| Everything else | | Denied |

## Where to find things

| What | Where |
|---|---|
| Rules and their configuration | `backend/src/main/java/.../rules/internal/`, [rules.yml](../backend/src/main/resources/rules.yml) |
| Database schema | [backend/src/main/resources/db/migration](../backend/src/main/resources/db/migration) |
| Screening API | `backend/src/main/java/.../ingestion/` |
| Dashboard API and login | `backend/src/main/java/.../review/internal/` |
| Dashboard | [frontend/src/app](../frontend/src/app) |
| End-to-end test and benchmark | [k6](../k6), [scripts](../scripts), [benchmark results](benchmark.md) |
