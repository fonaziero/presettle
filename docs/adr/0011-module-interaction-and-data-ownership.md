# ADR 0011: Module interaction and data ownership

- Status: Accepted
- Date: 2026-12-20

## Context
[ADR 0005](0005-modular-monolith.md) splits the backend into `ingestion`, `rules` and `review`, and
[ADR 0008](0008-data-access-with-jdbcclient.md) says each module owns its tables. The modules still
need to cooperate: a parsed message must reach the rules, and a payment held for review must reach the
analyst queue. Spring Modulith rejects dependency cycles, so the direction of each dependency matters.

## Decision
- **`rules` is the core.** It owns the domain types (`Payment`, `Account`, `Decision`), the screening
  transaction, and the `screenings` and `rule_hits` tables. It depends on no other module.
- **`ingestion` is the inbound adapter.** It parses `pacs.008` into `rules.Payment`, exposes
  `POST /v1/screenings`, authenticates API clients ([ADR 0009](0009-screening-api-authentication-with-api-keys.md))
  and calls `rules`.
- **`review` reacts to screenings.** `rules` publishes a `ScreeningCompleted` event; `review` listens,
  opens a case for every `REVIEW` decision and keeps its own copy of the payment in `review_cases`.
  `review` never reads the `rules` tables.
- **The listener is synchronous and runs in the screening transaction** (a plain `@EventListener`).
  The case is committed together with the screening or not at all, so no held payment can go missing
  from the queue.
- **`simulator`** (demo only) generates synthetic messages and submits them through `ingestion`.

## Alternatives considered
- **`@ApplicationModuleListener` (asynchronous, after commit) with the Spring Modulith event
  publication registry:** keeps the advisory lock shorter, but adds a registry table, retries and
  eventual consistency to reason about. Opening a case is a single insert, so the gain is small for v1.
- **`review` queries `screenings` directly:** simpler, but couples the modules through the schema.

## Consequences
- The review insert runs while the debtor account's advisory lock is held
  ([ADR 0004](0004-velocity-state-in-postgres-with-advisory-locks.md)); it must stay a few small
  inserts, with no external calls.
- Payment fields are stored twice (screening and review case). This is accepted: the case is a
  snapshot of what the analyst reviewed.
- Moving `review` to asynchronous events later only changes the listener, not the publisher.
