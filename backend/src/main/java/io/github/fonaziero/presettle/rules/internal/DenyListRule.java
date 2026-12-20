package io.github.fonaziero.presettle.rules.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/** Fires when the debtor or creditor account key exactly matches an entry on the list. */
record DenyListRule(Set<String> accountKeys, Decision action) implements Rule {

    static final String NAME = "DENY_LIST";

    DenyListRule {
        accountKeys = Set.copyOf(accountKeys);
    }

    @Override
    public Optional<RuleHit> evaluate(Payment payment, Instant now) {
        return reason("Debtor", payment.debtorAccount())
                .or(() -> reason("Creditor", payment.creditorAccount()))
                .map(reason -> new RuleHit(NAME, action, reason));
    }

    private Optional<String> reason(String party, Account account) {
        return accountKeys.contains(account.key())
                ? Optional.of(party + " account " + account.key() + " is on the deny list")
                : Optional.empty();
    }
}
