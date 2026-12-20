package io.github.fonaziero.presettle.rules;

import java.math.BigDecimal;
import java.util.UUID;

/** Builds synthetic payments for tests. */
public final class TestPayments {

    private TestPayments() {
    }

    public static Payment payment(String amount, Account debtor, Account creditor) {
        String id = UUID.randomUUID().toString();
        return new Payment("MSG-" + id, "E2E-" + id, new BigDecimal(amount), "USD",
                "Alex Example", debtor, "Sam Sample", creditor);
    }

    /** An account no other test uses, so tests sharing a database do not see each other's history. */
    public static Account uniqueAccount() {
        return new Account("USABA:500000001", UUID.randomUUID().toString());
    }
}
