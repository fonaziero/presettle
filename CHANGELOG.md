# Changelog

All notable changes to Presettle are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). The public API is the screening API
(`POST /v1/screenings`), the rules file format and the configuration properties.

## [Unreleased]

### Added
- The review queue says when it shows only the oldest 100 cases, with the real total, and points at History for
  the rest; the notice keeps its status paragraph in the page and changes only its text, so screen readers
  announce it
- The History page keeps its search, its status and its page in the URL, so a reload or a link shared with
  another analyst opens the same view
- The review queue shows how long each pending case has waited ("12 min", "2 h 5 min"), refreshed with the
  queue, so an analyst can see what has waited longest; the exact screening time stays in the row
- The screening API also accepts a message in an envelope with its Business Application Header
  (`AppHdr`, `head.001.001.02`), as FedNow sends it. The header is validated against its official schema
  and must name `pacs.008.001.08`; copies and possible duplicates (`CpyDplct`, `PssblDplct`) are rejected,
  so they never count twice in the rules; the bare `Document` is still accepted
  ([ADR 0012](docs/adr/0012-business-application-header-envelope.md)).
- The simulator sends every other message in an envelope.
- Protected Prometheus metrics for screening decisions, rule hits and screening execution duration.

## [1.0.0] - 2026-12-21

First release. With a single `docker compose up`, Presettle screens ISO 20022 `pacs.008` payments with
configurable fraud rules and an analyst reviews the ones held for review. See the [v1 scope](docs/SCOPE.md).

### Added
- Synchronous screening API, `POST /v1/screenings`: one `pacs.008.001.08` `Document` with one credit
  transfer in, `ALLOW`, `REVIEW` or `BLOCK` and the rules that fired out. Messages are validated against
  the official XSD, DTDs are rejected (XXE), and clients authenticate with hashed API keys
  ([ADR 0009](docs/adr/0009-screening-api-authentication-with-api-keys.md),
  [ADR 0010](docs/adr/0010-pacs008-parsing-with-jaxb-and-xsd-validation.md)).
- Four rules, each with its threshold and action in `rules.yml`: amount limit, velocity (count and sum per
  debtor account in a time window, safe under concurrent screenings), new payee and deny list.
- Persistence in PostgreSQL with Flyway: screenings, rule hits, review cases, analyst decisions and an
  audit trail.
- Angular analyst dashboard: review queue, case detail with the reasons each rule fired, approve or reject
  with a note, searchable history and login.
- Synthetic traffic simulator for the demo, with velocity burst, deny-listed account and large payment to a
  new payee scenarios.
- Docker Compose demo, OpenAPI docs (Swagger UI), architecture overview and ADRs, contributing guide,
  project page, CI with backend, dashboard and end-to-end tests, and a reproducible latency benchmark
  ([docs/benchmark.md](docs/benchmark.md)).

### Fixed
- The review queue kept showing an error and stopped refreshing after a single failed request.

[Unreleased]: https://github.com/fonaziero/presettle/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/fonaziero/presettle/releases/tag/v1.0.0
