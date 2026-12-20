package io.github.fonaziero.presettle.rules.internal;

import java.time.Instant;
import java.util.Optional;

import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/** A fraud rule. Rules are built from configuration (ADR 0003) by {@link RulesConfiguration}. */
public interface Rule {

    /**
     * @param payment the payment being screened
     * @param now     the screening time; history before it is visible, because the debtor account
     *                is locked (ADR 0004)
     * @return the hit if the rule fires
     */
    Optional<RuleHit> evaluate(Payment payment, Instant now);
}
