// Latency benchmark of POST /v1/screenings at a constant arrival rate. Run it with scripts/benchmark.sh.
//
// Traffic: 10,000 synthetic debtor accounts, each paying one of its 3 usual payees; mostly small
// payments (ALLOW) and about 2% large ones (REVIEW, which also opens a review case). Every request
// runs the whole screening: XML parsing and validation, the advisory lock, the rule queries, the
// inserts and the commit.
//
// A 30 s warm-up (JIT, connection pool) comes first; only the "measure" scenario is reported.
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

import { pacs008, waitUntilUp } from './lib/pacs008.js';

const RATE = Number(__ENV.RATE || 100); // screenings per second
const DURATION = __ENV.DURATION || '60s';
const DEBTORS = 10000;
const PAYEES_PER_DEBTOR = 3;
const LARGE_SHARE = 0.02;

const load = (startTime, duration) => ({
  executor: 'constant-arrival-rate',
  rate: RATE,
  timeUnit: '1s',
  duration,
  startTime,
  preAllocatedVUs: Math.max(20, RATE),
  maxVUs: Math.max(100, RATE * 4),
});

export const options = {
  scenarios: {
    warmup: load('0s', '30s'),
    measure: load('30s', DURATION),
  },
  // Reported, not a pass/fail target: the run fails only if requests fail.
  thresholds: {
    'http_req_duration{scenario:measure}': ['p(99)>=0'],
    'http_req_failed{scenario:measure}': ['rate<0.001'],
    'dropped_iterations{scenario:measure}': ['count>=0'],
  },
  summaryTrendStats: ['min', 'med', 'p(90)', 'p(99)', 'max'],
};

const decisions = new Counter('decisions');
const XML = { 'Content-Type': 'application/xml', 'X-API-Key': __ENV.API_KEY };
const run = Date.now().toString(36).toUpperCase();

export function setup() {
  waitUntilUp(`${__ENV.APP_URL}/actuator/health`);
}

export default function () {
  const n = Math.floor(Math.random() * DEBTORS);
  const large = Math.random() < LARGE_SHARE;
  const debtor = { agent: '500000001', id: `B${run}${n}`, name: 'Bench Debtor' };
  const creditor = {
    agent: '500000002',
    id: `B${run}${n}P${Math.floor(Math.random() * PAYEES_PER_DEBTOR)}`,
    name: 'Bench Payee',
  };
  const id = `${exec.scenario.name[0].toUpperCase()}${run}${exec.scenario.iterationInTest}`;
  const amount = large ? (12000 + Math.random() * 20000).toFixed(2) : (20 + Math.random() * 880).toFixed(2);

  const res = http.post(`${__ENV.APP_URL}/v1/screenings`,
    pacs008({ messageId: `M${id}`, endToEndId: `E${id}`, amount, debtor, creditor }),
    { headers: XML, tags: { name: 'POST /v1/screenings' } });
  if (check(res, { 'screened': (r) => r.status === 200 })) {
    decisions.add(1, { decision: res.json('decision') });
  }
}

export function handleSummary(data) {
  const latency = data.metrics['http_req_duration{scenario:measure}'].values;
  const requests = data.metrics['http_req_failed{scenario:measure}'].values;
  const dropped = data.metrics['dropped_iterations{scenario:measure}'];
  const result = {
    rate: RATE,
    duration: DURATION,
    requests: requests.passes + requests.fails,
    failed: requests.passes, // http_req_failed counts a failed request as a "pass" of the rate
    dropped: dropped ? dropped.values.count : 0,
    latencyMs: {
      p50: round(latency.med),
      p90: round(latency['p(90)']),
      p99: round(latency['p(99)']),
      max: round(latency.max),
    },
  };
  const text = `
Presettle screening benchmark: ${RATE} screenings/s for ${DURATION} (after a 30 s warm-up)
  requests ${result.requests}, failed ${result.failed}, dropped (rate not reached) ${result.dropped}
  latency  p50 ${result.latencyMs.p50} ms   p90 ${result.latencyMs.p90} ms   p99 ${result.latencyMs.p99} ms   max ${result.latencyMs.max} ms
`;
  return {
    stdout: text,
    [`/results/benchmark-${RATE}rps.json`]: JSON.stringify(result, null, 2) + '\n',
  };
}

function round(ms) {
  return Math.round(ms * 10) / 10;
}
