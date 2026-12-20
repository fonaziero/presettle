package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Earlier screenings the rules look at. Blocked payments are ignored: they never moved money, so
 * they neither count toward velocity nor make a payee known.
 */
public interface PaymentHistory {

    /** Count and total amount of payments from the account screened after {@code since}. */
    Totals paymentsSince(String debtorAccountKey, Instant since);

    /** Whether the debtor account has paid the creditor account before. */
    boolean hasPaid(String debtorAccountKey, String creditorAccountKey);

    record Totals(long count, BigDecimal amount) {}
}
