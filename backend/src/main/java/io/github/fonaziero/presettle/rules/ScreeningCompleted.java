package io.github.fonaziero.presettle.rules;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Published inside the screening transaction after a payment is screened and stored (see ADR 0011).
 * Regular event listeners run in the same transaction, while the debtor account's lock is held, so
 * they must stay short and make no external calls.
 * Transactional {@code AFTER_COMMIT} listeners run after a successful commit.
 */
public record ScreeningCompleted(
        UUID screeningId,
        String clientId,
        Payment payment,
        Decision decision,
        List<RuleHit> ruleHits,
        Instant screenedAt) {

    public ScreeningCompleted {
        ruleHits = List.copyOf(ruleHits);
    }
}
