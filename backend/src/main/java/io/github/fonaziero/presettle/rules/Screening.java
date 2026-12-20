package io.github.fonaziero.presettle.rules;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Result of screening one payment. */
public record Screening(UUID id, Decision decision, List<RuleHit> ruleHits, Instant screenedAt) {

    public Screening {
        ruleHits = List.copyOf(ruleHits);
    }
}
