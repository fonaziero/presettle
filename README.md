# Presettle

Open-source pre-settlement fraud screening for instant payments, built for smaller financial
institutions such as credit unions and community banks.

Instant payments settle in seconds and are hard to recover afterwards, so fraud checks must run
**before** settlement. Presettle screens ISO 20022 `pacs.008` credit transfers against configurable
rules and returns `ALLOW`, `REVIEW` or `BLOCK`, with an analyst dashboard for the payments held for review.

**Project page, with the architecture and design decisions explained:** https://fonaziero.github.io/presettle/

![The analyst dashboard: a held payment is reviewed and approved](site/demo.gif)

> **Status: v1.0.0 released.** The screening API, the rules, the analyst dashboard and the demo
> simulator work. See the [v1 scope](docs/SCOPE.md), the [architecture overview](docs/architecture.md),
> the [architecture decisions](docs/adr/) and the [changelog](CHANGELOG.md).

## Disclaimers
- **FedNow-oriented, not certified.** FedNow's own ISO 20022 specifications are available only to
  participants (via MyStandards). Presettle uses the public `pacs.008.001.08` schema and makes no
  claim of FedNow conformance.
- **Decision support, not compliance.** Presettle supports fraud decisions; it does not replace an
  institution's compliance program.
- **Synthetic data only.** Never load real customer data into the demo.

## Performance
On a developer workstation, screening takes **under 20 ms at p99 up to 500 screenings/s** (p50 under
5 ms), with the app, PostgreSQL and the load generator on the same machine. Hardware, method and how to
reproduce it: [docs/benchmark.md](docs/benchmark.md).

## Running locally
Requirements: Docker. To build without Docker, Java 25 and Node.js 24.

```sh
docker compose up --build
```

The demo starts a simulator that sends synthetic payments every few seconds, including fraud scenarios
(velocity burst, deny-listed mule account, large payment to a new payee).

- Analyst dashboard: http://localhost:4200, log in as `analyst` / `analyst` (demo only)
- API docs (Swagger UI): http://localhost:8080/swagger-ui.html
- Health check: http://localhost:8080/actuator/health

### Calling the screening API
`POST /v1/screenings` needs an API key ([ADR 0009](docs/adr/0009-screening-api-authentication-with-api-keys.md)).
Generate one, then give Presettle only its hash through a `.env` file next to `compose.yaml`:

```sh
./scripts/generate-api-key.sh          # prints the key (keep it secret) and its hash
```

On Windows (PowerShell):

```powershell
powershell -ExecutionPolicy Bypass -File scripts/generate-api-key.ps1
```

Then put the hash in `.env`, start the app and call the API:

```sh
cat > .env <<'ENV'
PRESETTLE_SCREENINGAPI_KEYS_0_CLIENTID=my-payment-system
PRESETTLE_SCREENINGAPI_KEYS_0_SHA256=<hash>
ENV
docker compose up -d app

curl -s http://localhost:8080/v1/screenings \
  -H 'Content-Type: application/xml' -H "X-API-Key: $PRESETTLE_API_KEY" \
  --data-binary @backend/src/test/resources/pacs008/valid.xml
```

The message can be the bare `pacs.008.001.08` `Document`, or an envelope with the Business Application
Header (`AppHdr`, `head.001.001.02`) followed by the `Document`, as FedNow sends it
([example](backend/src/test/resources/pacs008/enveloped.xml),
[ADR 0012](docs/adr/0012-business-application-header-envelope.md)).

The response is the decision (`ALLOW`, `REVIEW` or `BLOCK`) and the rules that fired. The key is a
bearer secret: outside a local demo, serve the API only over TLS (e.g. behind a reverse proxy).

### Monitoring with Prometheus

Presettle exposes screening metrics through `/actuator/prometheus`
using Micrometer's Prometheus registry.

The endpoint exposes:

- `presettle_screenings_total`: committed screenings by decision
  (`ALLOW`, `REVIEW`, `BLOCK`).
- `presettle_rule_hits_total`: committed screening rule hits by rule name.
- `presettle_screening_duration_seconds`: screening execution duration,
  including account lock waiting time but excluding the final transaction
  commit and HTTP message parsing.

Metrics do not include customer names, account numbers, payment IDs or
client IDs as labels. Counters are in-memory and reset when the application
restarts. A screening may trigger more than one rule.

The Prometheus endpoint requires HTTP Basic authentication with a dedicated
`prometheus` account. Access is denied when no monitoring password is
configured.

Generate a BCrypt password hash:

```sh
docker run --rm -it httpd:2.4-alpine htpasswd -nBC 10 prometheus
```

On Windows Git Bash, prefix the command with `winpty` if necessary.

Add the generated hash, without the `prometheus:` prefix, to the
git-ignored `.env` file:

```dotenv
PRESETTLE_METRICS_PASSWORD='{bcrypt}<bcrypt-hash>'
```

Restart the application:

```sh
docker compose up -d --build app
```

Retrieve the metrics using the monitoring password:

```sh
curl -fsS -u prometheus http://localhost:8080/actuator/prometheus
```

Outside a local demo, use HTTPS and restrict the metrics endpoint to
trusted monitoring networks. Never commit credentials or `.env` files.

### Rules
The default rules are in [rules.yml](backend/src/main/resources/rules.yml). To change them, write your own
file and point `PRESETTLE_RULES_FILE` at it; rules are read at startup.

### Development
Backend build and tests (needs Docker for Testcontainers):

```sh
cd backend
./mvnw verify
```

Dashboard: see [frontend/README.md](frontend/README.md).

End-to-end test of the whole Compose stack (screening API, then a review through the dashboard), the
same one CI runs. It starts its own copy of the stack, without host ports, so the demo can stay up:

```sh
./scripts/e2e.sh
```

## Contributing
Contributions are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Troubleshooting

- **Port already in use.** The demo binds `4200` (dashboard), `8080` (API) and `5432` (PostgreSQL), as set in `compose.yaml`. Stop the process using the port, or change the host side of the mapping in `compose.yaml` (for example `"4201:8080"`) and open the new port instead.
- **`401` from `POST /v1/screenings`.** The API key is missing or wrong. Send the key printed by `./scripts/generate-api-key.sh` in the `X-API-Key` header, and make sure the `.env` file next to `compose.yaml` contains the matching hash (`PRESETTLE_SCREENINGAPI_KEYS_0_SHA256`), not the key itself. Restart the stack after changing `.env` so the new values are picked up.
- **`400` from `POST /v1/screenings`.** The request body is not valid `pacs.008` XML. Compare it with the examples in the Swagger UI at http://localhost:8080/swagger-ui.html and check that the XML is well-formed and complete.
- **Backend tests fail to start.** They use Testcontainers, so Docker must be installed and running before you run the backend test suite.

## License

[Apache License 2.0](LICENSE)
