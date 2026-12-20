package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.RuleHit;

import static io.github.fonaziero.presettle.rules.TestPayments.payment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulesTest {

    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");
    private static final Account DEBTOR = new Account("USABA:500000001", "100200300");
    private static final Account CREDITOR = new Account("USABA:500000002", "400500600");

    @Nested
    class AmountLimit {

        private final AmountLimitRule rule = new AmountLimitRule(new BigDecimal("10000.00"), Decision.REVIEW);

        @Test
        void firesAboveTheThreshold() {
            RuleHit hit = rule.evaluate(payment("10000.01", DEBTOR, CREDITOR), NOW).orElseThrow();

            assertEquals(Decision.REVIEW, hit.action());
            assertEquals("Amount 10000.01 USD exceeds the limit of 10000 USD", hit.reason());
        }

        @Test
        void doesNotFireAtTheThreshold() {
            assertTrue(rule.evaluate(payment("10000.00", DEBTOR, CREDITOR), NOW).isEmpty());
        }
    }

    @Nested
    class Velocity {

        private final FakeHistory history = new FakeHistory();

        @Test
        void firesWhenThisPaymentExceedsTheCount() {
            history.totals = new PaymentHistory.Totals(5, new BigDecimal("500"));
            var rule = new VelocityRule(history, Duration.ofMinutes(10), 5, null, Decision.REVIEW);

            RuleHit hit = rule.evaluate(payment("100", DEBTOR, CREDITOR), NOW).orElseThrow();

            assertEquals("6 payments totalling 600 USD from the debtor account in the last 10min (limit 5 payments)",
                    hit.reason());
            assertEquals(NOW.minus(Duration.ofMinutes(10)), history.since);
        }

        @Test
        void doesNotFireAtTheCount() {
            history.totals = new PaymentHistory.Totals(4, new BigDecimal("400"));
            var rule = new VelocityRule(history, Duration.ofMinutes(10), 5, null, Decision.REVIEW);

            assertTrue(rule.evaluate(payment("100", DEBTOR, CREDITOR), NOW).isEmpty());
        }

        @Test
        void firesWhenTheTotalExceedsTheAmount() {
            history.totals = new PaymentHistory.Totals(1, new BigDecimal("20000"));
            var rule = new VelocityRule(history, Duration.ofHours(1), null, new BigDecimal("25000"), Decision.BLOCK);

            RuleHit hit = rule.evaluate(payment("5000.01", DEBTOR, CREDITOR), NOW).orElseThrow();

            assertEquals(Decision.BLOCK, hit.action());
            assertTrue(hit.reason().endsWith("in the last 1h (limit 25000 USD)"), hit.reason());
        }
    }

    @Nested
    class NewPayee {

        private final FakeHistory history = new FakeHistory();

        @Test
        void firesOnTheFirstPaymentToTheCreditor() {
            var rule = new NewPayeeRule(history, BigDecimal.ZERO, Decision.REVIEW);

            assertTrue(rule.evaluate(payment("1", DEBTOR, CREDITOR), NOW).isPresent());
        }

        @Test
        void doesNotFireForAKnownCreditor() {
            history.paid.add(DEBTOR.key() + ">" + CREDITOR.key());
            var rule = new NewPayeeRule(history, BigDecimal.ZERO, Decision.REVIEW);

            assertTrue(rule.evaluate(payment("1", DEBTOR, CREDITOR), NOW).isEmpty());
        }

        @Test
        void ignoresAmountsBelowTheMinimum() {
            var rule = new NewPayeeRule(history, new BigDecimal("1000"), Decision.REVIEW);

            assertTrue(rule.evaluate(payment("999.99", DEBTOR, CREDITOR), NOW).isEmpty());
        }
    }

    @Nested
    class DenyList {

        @Test
        void firesForADeniedCreditor() {
            var rule = new DenyListRule(Set.of(CREDITOR.key()), Decision.BLOCK);

            RuleHit hit = rule.evaluate(payment("1", DEBTOR, CREDITOR), NOW).orElseThrow();

            assertEquals("Creditor account USABA:500000002/400500600 is on the deny list", hit.reason());
        }

        @Test
        void firesForADeniedDebtor() {
            var rule = new DenyListRule(Set.of(DEBTOR.key()), Decision.BLOCK);

            assertTrue(rule.evaluate(payment("1", DEBTOR, CREDITOR), NOW).isPresent());
        }

        @Test
        void requiresAnExactMatch() {
            var rule = new DenyListRule(Set.of("USABA:500000002/40050060"), Decision.BLOCK);

            assertTrue(rule.evaluate(payment("1", DEBTOR, CREDITOR), NOW).isEmpty());
        }
    }

    static class FakeHistory implements PaymentHistory {

        Totals totals = new Totals(0, BigDecimal.ZERO);
        Instant since;
        final Set<String> paid = new HashSet<>();

        @Override
        public Totals paymentsSince(String debtorAccountKey, Instant since) {
            this.since = since;
            return totals;
        }

        @Override
        public boolean hasPaid(String debtorAccountKey, String creditorAccountKey) {
            return paid.contains(debtorAccountKey + ">" + creditorAccountKey);
        }
    }
}
