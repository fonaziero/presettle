package io.github.fonaziero.presettle.rules.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/** Data access for the rules module's tables, with handwritten SQL (ADR 0008). */
@Repository
public class ScreeningRepository implements PaymentHistory {

    private final JdbcClient jdbc;

    ScreeningRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Takes a transaction-scoped advisory lock on the account, waiting if another screening holds it.
     * Released at commit or rollback (ADR 0004). Must run inside a transaction.
     */
    public void lockAccount(String accountKey) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", accountKey)
                .query((RowCallbackHandler) row -> { });
    }

    @Override
    public Totals paymentsSince(String debtorAccountKey, Instant since) {
        return jdbc.sql("""
                        select count(*) as payments, coalesce(sum(amount), 0) as total
                        from screenings
                        where debtor_account_key = :debtor
                          and screened_at > :since
                          and decision <> 'BLOCK'
                        """)
                .param("debtor", debtorAccountKey)
                .param("since", Timestamp.from(since))
                .query((row, n) -> new Totals(row.getLong("payments"), row.getBigDecimal("total")))
                .single();
    }

    @Override
    public boolean hasPaid(String debtorAccountKey, String creditorAccountKey) {
        return jdbc.sql("""
                        select exists (
                            select 1 from screenings
                            where debtor_account_key = :debtor
                              and creditor_account_key = :creditor
                              and decision <> 'BLOCK')
                        """)
                .param("debtor", debtorAccountKey)
                .param("creditor", creditorAccountKey)
                .query(Boolean.class)
                .single();
    }

    public void insert(UUID id, String clientId, Payment payment, Decision decision, List<RuleHit> hits,
            Instant screenedAt) {
        jdbc.sql("""
                        insert into screenings (id, client_id, direction, message_id, end_to_end_id, amount,
                            currency, debtor_name, debtor_account_key, creditor_name, creditor_account_key,
                            decision, screened_at)
                        values (:id, :clientId, 'OUTBOUND', :messageId, :endToEndId, :amount,
                            :currency, :debtorName, :debtorKey, :creditorName, :creditorKey,
                            :decision, :screenedAt)
                        """)
                .param("id", id)
                .param("clientId", clientId)
                .param("messageId", payment.messageId())
                .param("endToEndId", payment.endToEndId())
                .param("amount", payment.amount())
                .param("currency", payment.currency())
                .param("debtorName", payment.debtorName())
                .param("debtorKey", payment.debtorAccount().key())
                .param("creditorName", payment.creditorName())
                .param("creditorKey", payment.creditorAccount().key())
                .param("decision", decision.name())
                .param("screenedAt", Timestamp.from(screenedAt))
                .update();
        for (RuleHit hit : hits) {
            jdbc.sql("insert into rule_hits (screening_id, rule, action, reason) values (:id, :rule, :action, :reason)")
                    .param("id", id)
                    .param("rule", hit.rule())
                    .param("action", hit.action().name())
                    .param("reason", hit.reason())
                    .update();
        }
    }
}
