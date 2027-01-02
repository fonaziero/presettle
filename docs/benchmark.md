# Latency benchmark

How long `POST /v1/screenings` takes at a constant arrival rate, measured with
[k6](https://k6.io). Every request is a full screening: API key check, XML parsing and XSD validation,
the debtor account lock, the rule queries, the inserts (and a review case for `REVIEW` decisions) and
the commit.

## Prometheus metrics overhead

Measured on 2026-12-31 using the existing k6 benchmark at
50 screenings/s for 60 seconds after a 30-second warm-up.

Environment: Windows 11, Docker Desktop 29.1.3, 16 CPUs and
approximately 3.67 GiB of memory available to Docker.

The baseline used commit `3d0a934`. Each run used a fresh
benchmark database. No external Prometheus scraper was running.

| Configuration | Requests | Failed | Dropped | p50 | p90 | p99 | Max |
|---|---:|---:|---:|---:|---:|---:|---:|
| Baseline 1 | 3000 | 0 | 0 | 5.3 ms | 9.1 ms | 21.6 ms | 100.4 ms |
| Baseline 2 | 3001 | 0 | 0 | 6.0 ms | 10.7 ms | 22.9 ms | 46.5 ms |
| Metrics enabled 1 | 2949 | 0 | 52 | 11.4 ms | 861.6 ms | 2567.7 ms | 2985.7 ms |
| Metrics enabled 2 | 3000 | 0 | 0 | 8.6 ms | 18.9 ms | 36.6 ms | 61.0 ms |

The metrics-enabled runs showed higher median and tail latency.
The first run also experienced substantial latency variation and
dropped iterations, which were not reproduced in the second run.

These measurements do not isolate the instrumentation overhead
from environmental variability. Further controlled measurements
are needed before drawing a definitive performance conclusion.

## Results

Measured on 2026-12-20, one run per rate, 60 s each after a 30 s warm-up. The rates ran one after
another against the same database, which started empty, with no other load and the simulator off.

| Rate (screenings/s) | Requests | Failed | p50 | p90 | p99 | Max |
|---:|---:|---:|---:|---:|---:|---:|
| 100 | 6,001 | 0 | 2.8 ms | 3.6 ms | 7.7 ms | 26.4 ms |
| 250 | 15,001 | 0 | 2.2 ms | 3.9 ms | 5.6 ms | 24.3 ms |
| 500 | 30,001 | 0 | 4.6 ms | 6.1 ms | 18.5 ms | 184.2 ms |
| 1000 | 60,001 | 0 | 4.8 ms | 7.4 ms | 723.3 ms | 927.3 ms |

Up to 500 screenings/s, 99% of screenings finish in under 20 ms. At 1000/s the median is still under
5 ms, but the tail grows to about 0.7 s: requests start to queue. The bottleneck was not investigated;
the first suspect is the default database connection pool (10 connections). For comparison, a credit
union sending 100,000 payments a day averages about 1.2 payments/s.

**Hardware:** Intel Core i7-13700 (24 threads), 32 GB RAM, Windows 11, Docker Desktop 27.1 (WSL 2,
24 CPUs and 15.5 GB available to Docker). The app, PostgreSQL and k6 all ran on this machine, in
Docker, with default settings (no JVM or PostgreSQL tuning). Treat the numbers as an order of
magnitude, not a capacity guarantee: run the benchmark on your own hardware.

## Traffic
- 10,000 synthetic debtor accounts, each paying one of its 3 usual payees.
- Most payments are 20–900 USD and are allowed; about 2% are 12,000–32,000 USD and are held for review
  (amount limit, and new payee the first time).
- The default [rules](../backend/src/main/resources/rules.yml) are on.
- Latency is measured by k6 from the request to the full response, over the Docker network.

## Reproducing
Requirements: Docker with Compose v2.24+ and OpenSSL (on Windows, use Git Bash).

```sh
./scripts/benchmark.sh                                   # 50, 100 and 200 screenings/s
RATES="100 250 500 1000" DURATION=60s ./scripts/benchmark.sh   # the runs above
```

The script starts its own copy of the app and PostgreSQL (no host ports, a throwaway API key), runs
[k6/benchmark.js](../k6/benchmark.js) at each rate, prints the results, writes them to
`k6/results/benchmark-<rate>rps.json` and removes the stack. A run fails if more than 0.1% of the
requests fail.
