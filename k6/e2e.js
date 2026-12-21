// End-to-end test of the Docker Compose demo: screens payments through the API, then reviews one
// through the dashboard's nginx proxy, as an analyst would. Run it with scripts/e2e.sh.
//
// It is a functional test, not a load test: one user, one pass. Any failed check fails the run.
import http from 'k6/http';
import { check, fail, group } from 'k6';

import { pacs008, waitUntilUp } from './lib/pacs008.js';

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: { checks: ['rate==1'] },
};

const APP = __ENV.APP_URL;
const DASHBOARD = __ENV.DASHBOARD_URL;
const XML = { 'Content-Type': 'application/xml', 'X-API-Key': __ENV.API_KEY };

// Accounts unique to this run, so the rules see a clean history.
const run = Date.now().toString(36).toUpperCase();
const debtor = { agent: '500000001', id: `E2E${run}0`, name: 'Erin Endtoend' };
const usualPayee = { agent: '500000002', id: `E2E${run}1`, name: 'Usual Payee' };
const newPayee = { agent: '500000003', id: `E2E${run}2`, name: 'New Payee' };
const mule = { agent: '500000099', id: '990000001', name: 'Mule Account' }; // on the demo deny list

export function setup() {
  waitUntilUp(`${APP}/actuator/health`);
  waitUntilUp(`${DASHBOARD}/`);
}

export default function () {
  let review; // the payment held for review, screened below

  group('screening API', () => {
    const allowed = screen('1', '250.00', usualPayee);
    must(allowed, 'small payment is allowed', (r) => r.status === 200 && r.json('decision') === 'ALLOW');

    review = screen('2', '15000.00', newPayee);
    must(review, 'large payment to a new payee is held for review', (r) =>
      r.status === 200 && r.json('decision') === 'REVIEW' &&
      sameItems(r.json('ruleHits').map((h) => h.rule), ['AMOUNT_LIMIT', 'NEW_PAYEE']));

    const blocked = screen('3', '80.00', mule);
    must(blocked, 'payment to a deny-listed account is blocked', (r) =>
      r.status === 200 && r.json('decision') === 'BLOCK');

    must(http.post(`${APP}/v1/screenings`, message('4', '10.00', usualPayee), {
      headers: { 'Content-Type': 'application/xml' },
    }), 'screening without an API key is rejected', (r) => r.status === 401);

    must(http.post(`${APP}/v1/screenings`, '<Document/>', { headers: XML }),
      'invalid message is rejected', (r) => r.status === 400);
  });

  const screeningId = review.json('screeningId');
  const endToEndId = `E2E${run}2`;

  group('analyst dashboard', () => {
    must(http.get(`${DASHBOARD}/`), 'dashboard is served', (r) => r.status === 200 && r.body.includes('<app-root'));
    // The CSP blocks inline scripts, so the page must not need one (e.g. to load its stylesheet).
    must(http.get(`${DASHBOARD}/`), 'dashboard needs no inline script', (r) => !/<script>/.test(r.body));
    must(http.get(`${DASHBOARD}/reviews/${screeningId}`), 'deep links fall back to the app', (r) => r.status === 200);

    must(http.get(`${DASHBOARD}/api/session`), 'session starts anonymous', (r) =>
      r.status === 200 && r.json('authenticated') === false);
    must(http.post(`${DASHBOARD}/api/login`, { username: 'analyst', password: 'analyst' }, csrf()),
      'analyst logs in', (r) => r.status === 204);
    must(http.get(`${DASHBOARD}/api/session`), 'session is the analyst', (r) =>
      r.json('authenticated') === true && r.json('username') === 'analyst');

    must(http.get(`${DASHBOARD}/api/reviews?status=PENDING&q=${endToEndId}`), 'case is in the queue', (r) =>
      r.status === 200 && r.json('total') === 1 && r.json('items.0.screeningId') === screeningId);
    must(http.get(`${DASHBOARD}/api/reviews?q=E2E${run}3`), 'blocked payment opens no case', (r) =>
      r.status === 200 && r.json('total') === 0);
    must(http.get(`${DASHBOARD}/api/reviews/${screeningId}`), 'case shows why it was held', (r) =>
      r.status === 200 && r.json('ruleHits').length === 2);

    const decision = JSON.stringify({ outcome: 'APPROVE', note: 'Customer confirmed by phone (e2e test).' });
    const json = { 'Content-Type': 'application/json' };
    must(http.post(`${DASHBOARD}/api/reviews/${screeningId}/decision`, decision, { headers: json }),
      'decision without a CSRF token is refused', (r) => r.status === 403);
    must(http.post(`${DASHBOARD}/api/reviews/${screeningId}/decision`, decision, csrf(json)),
      'analyst approves the case', (r) =>
        r.status === 200 && r.json('summary.status') === 'APPROVED' && r.json('summary.decidedBy') === 'analyst');
    must(http.post(`${DASHBOARD}/api/reviews/${screeningId}/decision`, decision, csrf(json)),
      'a case is decided only once', (r) => r.status === 409);
    must(http.get(`${DASHBOARD}/api/reviews?status=APPROVED&q=${endToEndId}`), 'case is in the history', (r) =>
      r.status === 200 && r.json('total') === 1);

    must(http.post(`${DASHBOARD}/api/logout`, null, csrf()), 'analyst logs out', (r) => r.status === 204);
    must(http.get(`${DASHBOARD}/api/reviews`), 'queue needs a login', (r) => r.status === 401);
  });
}

function message(seq, amount, creditor) {
  return pacs008({ messageId: `MSG${run}${seq}`, endToEndId: `E2E${run}${seq}`, amount, debtor, creditor });
}

function screen(seq, amount, creditor) {
  return http.post(`${APP}/v1/screenings`, message(seq, amount, creditor), { headers: XML });
}

// Spring Security keeps the CSRF token in the XSRF-TOKEN cookie and expects it back in a header,
// as Angular does. The token changes at login, so it is read again for every request.
function csrf(headers = {}) {
  const token = http.cookieJar().cookiesForURL(DASHBOARD)['XSRF-TOKEN'];
  if (!token) {
    fail('no XSRF-TOKEN cookie');
  }
  return { headers: { ...headers, 'X-XSRF-TOKEN': token[0] } };
}

// A failed step makes the later ones meaningless, so stop at the first one.
function must(res, name, predicate) {
  if (!check(res, { [name]: predicate })) {
    fail(`${name}: HTTP ${res.status} ${res.body}`);
  }
}

function sameItems(a, b) {
  return a.length === b.length && b.every((x) => a.includes(x));
}
