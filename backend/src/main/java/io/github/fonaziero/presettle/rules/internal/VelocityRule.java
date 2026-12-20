package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/**
 * Fires when the payments from the debtor account within the window, this one included, exceed a
 * count or a total amount. Either limit may be {@code null} (not checked), but not both.
 * Correct under concurrency only because the screening holds the account's lock (ADR 0004).
 */
record VelocityRule(PaymentHistory history, Duration window, Integer maxCount, BigDecimal maxAmount,
        Decision action) implements Rule {

    static final String NAME = "VELOCITY";

    @Override
    public Optional<RuleHit> evaluate(Payment payment, Instant now) {
        PaymentHistory.Totals earlier =
                history.paymentsSince(payment.debtorAccount().key(), now.minus(window));
        long count = earlier.count() + 1;
        BigDecimal total = earlier.amount().add(payment.amount());

        boolean countExceeded = maxCount != null && count > maxCount;
        boolean amountExceeded = maxAmount != null && total.compareTo(maxAmount) > 0;
        if (!countExceeded && !amountExceeded) {
            return Optional.empty();
        }
        String limits = countExceeded && amountExceeded
                ? "limits %d payments, %s".formatted(maxCount, Amounts.format(maxAmount, payment.currency()))
                : countExceeded
                        ? "limit %d payments".formatted(maxCount)
                        : "limit %s".formatted(Amounts.format(maxAmount, payment.currency()));
        return Optional.of(new RuleHit(NAME, action,
                "%d payments totalling %s from the debtor account in the last %s (%s)".formatted(
                        count, Amounts.format(total, payment.currency()), Amounts.format(window), limits)));
    }
}
