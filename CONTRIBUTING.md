# Contributing to Presettle

Thanks for your interest! Presettle is a small project: bug reports, documentation fixes, tests and new
rules are all welcome. Issues labeled
[`good first issue`](https://github.com/fonaziero/presettle/labels/good%20first%20issue) are a good
place to start.

## Before you start
- **Open an issue first** for anything bigger than a small fix, so we can agree on the approach before
  you spend time on it. Check the [v1 scope](docs/SCOPE.md): some features are deliberately out of scope.
- **Architecture decisions are recorded in [docs/adr](docs/adr/).** A change that goes against an
  accepted ADR needs a new ADR first, proposed in the issue or the pull request. The
  [architecture overview](docs/architecture.md) shows how the parts fit together.
- **Synthetic data only.** Never add real customer data, real account numbers, or messages copied from
  a production system, not even in tests. Use the simulator or invent the values.
- **No secrets.** Never commit API keys, passwords or `.env` files.
- **No FedNow conformance claims.** Presettle uses the public `pacs.008.001.08` schema; FedNow is the
  target context, not a certification.

## Setting up
You need Docker. To build without Docker, you also need Java 25 and Node.js 24.

```sh
docker compose up --build             # the whole demo, see README.md
cd backend && ./mvnw verify           # backend tests (Testcontainers starts PostgreSQL in Docker)
cd frontend && npm ci && npx ng test  # dashboard tests
./scripts/e2e.sh                      # end-to-end test of the Compose stack
```

On Windows, run the shell scripts in Git Bash.

## Making a change
- **Keep pull requests small**, one change each. Small PRs get reviewed faster.
- **Add or update tests.** Backend rules and the parser have unit tests; anything that touches the
  database has an integration test against a real PostgreSQL (no mocks of the database). CI runs the
  backend, dashboard and end-to-end tests on every pull request, and they must pass.
- **Respect module boundaries.** The backend modules (`ingestion`, `rules`, `review`, `simulator`) may
  use each other only through their public packages, and each one owns its own tables. `ModularityTests`
  checks this.
- **Write docs and code comments in English.** Update the README or the docs when behaviour changes.
- **Commit messages** follow [Conventional Commits](https://www.conventionalcommits.org/):
  `feat(rules): ...`, `fix(simulator): ...`, `docs: ...`, `test(e2e): ...`. The scope is the module or
  area. The body explains why, not only what.

## Adding a rule
1. Implement `Rule` in `backend/src/main/java/io/github/fonaziero/presettle/rules/internal/`. A rule
   returns a `RuleHit` with a reason an analyst can read, or nothing. If it reads history, use
   `PaymentHistory`, and remember that the debtor account is locked while rules run (ADR 0004): keep
   queries indexed and never call external systems.
2. Add its settings (`enabled`, threshold, `action`) to `RulesProperties`, with validation, and build it
   in `RulesConfiguration`.
3. Document it in `rules.yml` and in the rules table of [docs/SCOPE.md](docs/SCOPE.md).
4. Add unit tests in `RulesTest`, and a label for it in the dashboard's `rule-label.pipe.ts`.

## Reporting a security issue
Please do not open a public issue for a vulnerability. Use GitHub's
[private vulnerability reporting](https://github.com/fonaziero/presettle/security/advisories/new) instead.

## License
By contributing, you agree that your contributions are licensed under the
[Apache License 2.0](LICENSE).
