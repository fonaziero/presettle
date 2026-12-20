package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/**
 * Fires on the first payment from the debtor account to the creditor account, when the amount is at
 * least {@code minAmount} (zero checks every first payment).
 */
record NewPayeeRule(PaymentHistory history, BigDecimal minAmount, Decision action) implements Rule {

    static final String NAME = "NEW_PAYEE";

    @Override
    public Optional<RuleHit> evaluate(Payment payment, Instant now) {
        if (payment.amount().compareTo(minAmount) < 0
                || history.hasPaid(payment.debtorAccount().key(), payment.creditorAccount().key())) {
            return Optional.empty();
        }
        return Optional.of(new RuleHit(NAME, action,
                "First payment from this debtor account to creditor account " + payment.creditorAccount().key()));
    }
}
