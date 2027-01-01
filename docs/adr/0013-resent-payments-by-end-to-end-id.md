# ADR 0013: Recognize a payment sent again with the same end-to-end id

- Status: Proposed
- Date: 2027-01-01
- Related: [ADR 0004](0004-velocity-state-in-postgres-with-advisory-locks.md),
  [ADR 0011](0011-module-interaction-and-data-ownership.md),
  [ADR 0012](0012-business-application-header-envelope.md), decision 6

## Context
Since ADR 0012, a message whose header marks it as a copy or a possible duplicate is rejected. A calling
system can still send the same payment again as a new message, for example after a timeout, with the same
`EndToEndId`. Presettle then screens it a second time: the velocity rule counts it twice, the payee history
gets a second row and a `REVIEW` decision opens a second review case. The `screenings` table has no
constraint on the end-to-end id (issue #37).

In ISO 20022 the `EndToEndId` is assigned by the initiating party and is only meant to be unique on its
side, so two calling systems can use the same value for different payments. When the initiating party
gives no reference, the field holds the literal `NOTPROVIDED`.

## Decision
1. **Key:** a payment is the same payment when it has the same `client_id` (the calling system, from its
   API key, ADR 0009) and the same `end_to_end_id`. An end-to-end id alone is not a key.
2. **`NOTPROVIDED`:** a message whose `EndToEndId` is `NOTPROVIDED` is never treated as a resend and is
   screened as before, since the value does not identify a payment.
3. **Same details:** a resend has the same details when the amount, the currency, the debtor account key
   and the creditor account key all equal the first screening's. These fields are already stored in
   `screenings`, so no separate fingerprint column is needed.
4. **Resend with the same details:** answer `200` with the first screening as it was stored (its id,
   decision, rule hits and time), and store nothing again. The caller that timed out gets the answer it was
   waiting for, with no second path to handle.
5. **Same key with different details:** answer `409` and store nothing. Returning the earlier decision would
   answer for a different payment, and screening it as new would break the key.
6. **Where the check runs:** in `rules`, which owns `screenings` (ADR 0011). `ScreeningService` looks up
   `(client_id, end_to_end_id)` after taking the debtor account's advisory lock (ADR 0004) and before
   running the rules. A resend has the same debtor account, so two resends that arrive together already
   wait for each other on that lock, and the second one finds the first one's committed row.
7. **Database constraint:** a migration adds a partial unique index on `screenings (client_id,
   end_to_end_id) where end_to_end_id <> 'NOTPROVIDED'`. It is the backstop for what the lock does not
   serialize, such as the same key arriving with a different debtor account at the same time. A unique
   violation on insert is handled as decision 5.
8. **Events:** a resend answered from the first screening publishes no `ScreeningCompleted`, so no review
   case is opened and no metric is counted again.

## Alternatives considered
- **Unique on `end_to_end_id` alone:** simple, but rejects a legitimate payment from another calling system
  that happens to use the same value.
- **Deduplicate by the header's `BizMsgIdr`:** a resend is a new message with a new `BizMsgIdr`, the header
  is optional and its data is not stored (ADR 0012, decision 7).
- **Check then insert without the lock or the index:** two resends arriving together could both pass the
  check and both reach the velocity rule.
- **Answer `409` to a resend with the same details:** the caller would have to fetch the decision
  separately, which needs `GET /v1/screenings/{id}` (issue #39) first.
- **Screen the same key with different details as a new payment and log a warning:** the key would no
  longer identify one payment, and the velocity rule could count a resend that changed only its amount.
- **A hash of the payment as a fingerprint column:** the fields are already stored, so comparing them keeps
  the schema smaller and the comparison readable.

## Consequences
- A resent payment no longer counts twice in the velocity rule or the payee history, and opens no second
  review case.
- The key has no time limit: a calling system that reuses an end-to-end id months later gets the earlier
  answer, or a `409` if the details differ. Reuse by the same initiating party goes against ISO 20022, so this is accepted.
- The resend returns the decision as it was made. If an analyst has since approved or rejected a `REVIEW`
  case, the resend still says `REVIEW`; the case's outcome is read in the dashboard.
- The migration fails if the table already holds duplicate keys. On an existing database, those rows have
  to be found and resolved before upgrading; the migration notes say how to list them.
- One more index on the insert path, inside the screening transaction; the latency benchmark should be run
  again.
- Integration tests cover a resend with the same details, the same id with different details, two resends
  at the same time, the same id from two calling systems, and `NOTPROVIDED`.
