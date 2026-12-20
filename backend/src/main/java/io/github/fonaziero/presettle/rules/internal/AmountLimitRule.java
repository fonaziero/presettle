package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/** Fires when the amount exceeds a threshold. */
record AmountLimitRule(BigDecimal threshold, Decision action) implements Rule {

    static final String NAME = "AMOUNT_LIMIT";

    @Override
    public Optional<RuleHit> evaluate(Payment payment, Instant now) {
        if (payment.amount().compareTo(threshold) <= 0) {
            return Optional.empty();
        }
        return Optional.of(new RuleHit(NAME, action, "Amount %s exceeds the limit of %s".formatted(
                Amounts.format(payment.amount(), payment.currency()),
                Amounts.format(threshold, payment.currency()))));
    }
}
