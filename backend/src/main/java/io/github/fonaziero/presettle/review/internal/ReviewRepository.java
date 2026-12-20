package io.github.fonaziero.presettle.review.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.fonaziero.presettle.review.internal.ReviewModels.AuditEvent;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Detail;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Hit;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Outcome;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Page;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Status;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Summary;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;
import io.github.fonaziero.presettle.rules.ScreeningCompleted;

/** Data access for the review module's tables, with handwritten SQL (ADR 0008). */
@Repository
class ReviewRepository {

    private static final String SUMMARY_COLUMNS = """
            c.screening_id, c.end_to_end_id, c.amount, c.currency, c.debtor_name, c.debtor_account_key,
            c.creditor_name, c.creditor_account_key, c.status, c.screened_at, c.decided_by, c.decided_at,
            array(select h.rule from review_case_hits h where h.screening_id = c.screening_id order by h.rule) as rules
            """;

    private final JdbcClient jdbc;

    ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void open(ScreeningCompleted screening) {
        Payment payment = screening.payment();
        jdbc.sql("""
                        insert into review_cases (screening_id, client_id, message_id, end_to_end_id, amount, currency,
                            debtor_name, debtor_account_key, creditor_name, creditor_account_key, screened_at, status)
                        values (:id, :clientId, :messageId, :endToEndId, :amount, :currency,
                            :debtorName, :debtorKey, :creditorName, :creditorKey, :screenedAt, 'PENDING')
                        """)
                .param("id", screening.screeningId())
                .param("clientId", screening.clientId())
                .param("messageId", payment.messageId())
                .param("endToEndId", payment.endToEndId())
                .param("amount", payment.amount())
                .param("currency", payment.currency())
                .param("debtorName", payment.debtorName())
                .param("debtorKey", payment.debtorAccount().key())
                .param("creditorName", payment.creditorName())
                .param("creditorKey", payment.creditorAccount().key())
                .param("screenedAt", Timestamp.from(screening.screenedAt()))
                .update();
        for (RuleHit hit : screening.ruleHits()) {
            jdbc.sql("""
                            insert into review_case_hits (screening_id, rule, action, reason)
                            values (:id, :rule, :action, :reason)
                            """)
                    .param("id", screening.screeningId())
                    .param("rule", hit.rule())
                    .param("action", hit.action().name())
                    .param("reason", hit.reason())
                    .update();
        }
        audit(screening.screeningId(), screening.screenedAt(), screening.clientId(), "CASE_OPENED",
                "Held for review by " + screening.ruleHits().stream().map(RuleHit::rule).toList());
    }

    /**
     * Lists cases. Pending cases come oldest first (a queue); decided ones newest first (a history).
     *
     * @param status filter, or {@code null} for all
     * @param query  text matched against ids, names and accounts, or {@code null}
     */
    Page<Summary> find(Status status, String query, int page, int size) {
        String where = """
                where (cast(:status as text) is null or c.status = :status)
                  and (cast(:pattern as text) is null
                       or c.end_to_end_id ilike :pattern or c.message_id ilike :pattern
                       or c.debtor_name ilike :pattern or c.creditor_name ilike :pattern
                       or c.debtor_account_key ilike :pattern or c.creditor_account_key ilike :pattern)
                """;
        String order = status == Status.PENDING ? "c.screened_at asc" : "c.screened_at desc";
        String statusParam = status == null ? null : status.name();
        String pattern = query == null || query.isBlank() ? null : "%" + escapeLike(query.strip()) + "%";

        List<Summary> items = jdbc.sql("select " + SUMMARY_COLUMNS + " from review_cases c " + where
                        + " order by " + order + " limit :size offset :offset")
                .param("status", statusParam)
                .param("pattern", pattern)
                .param("size", size)
                .param("offset", (long) page * size)
                .query((row, n) -> summary(row))
                .list();
        long total = jdbc.sql("select count(*) from review_cases c " + where)
                .param("status", statusParam)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        return new Page<>(items, total, page, size);
    }

    Optional<Detail> find(UUID screeningId) {
        return jdbc.sql("select " + SUMMARY_COLUMNS + ", c.client_id, c.message_id, c.note"
                        + " from review_cases c where c.screening_id = :id")
                .param("id", screeningId)
                .query((row, n) -> new Detail(summary(row), row.getString("client_id"),
                        row.getString("message_id"), row.getString("note"), hits(screeningId),
                        auditTrail(screeningId)))
                .optional();
    }

    /**
     * Records the analyst's decision and its audit event in one statement, so neither can exist
     * without the other. Returns false if the case is not pending (already decided, or unknown).
     */
    boolean decide(UUID screeningId, Outcome outcome, String analyst, String note, Instant now) {
        int audited = jdbc.sql("""
                        with decided as (
                            update review_cases
                            set status = :status, decided_by = :analyst, decided_at = :now, note = :note
                            where screening_id = :id and status = 'PENDING'
                            returning screening_id)
                        insert into audit_events (screening_id, occurred_at, actor, action, details)
                        select screening_id, :now, :analyst, :status, :note from decided
                        """)
                .param("status", outcome.status.name())
                .param("analyst", analyst)
                .param("now", Timestamp.from(now))
                .param("note", note)
                .param("id", screeningId)
                .update();
        return audited == 1;
    }

    private void audit(UUID screeningId, Instant at, String actor, String action, String details) {
        jdbc.sql("""
                        insert into audit_events (screening_id, occurred_at, actor, action, details)
                        values (:id, :at, :actor, :action, :details)
                        """)
                .param("id", screeningId)
                .param("at", Timestamp.from(at))
                .param("actor", actor)
                .param("action", action)
                .param("details", details)
                .update();
    }

    private List<Hit> hits(UUID screeningId) {
        return jdbc.sql("select rule, action, reason from review_case_hits where screening_id = :id order by rule")
                .param("id", screeningId)
                .query((row, n) -> new Hit(row.getString("rule"), row.getString("action"), row.getString("reason")))
                .list();
    }

    private List<AuditEvent> auditTrail(UUID screeningId) {
        return jdbc.sql("""
                        select occurred_at, actor, action, details from audit_events
                        where screening_id = :id order by occurred_at, id
                        """)
                .param("id", screeningId)
                .query((row, n) -> new AuditEvent(instant(row, "occurred_at"), row.getString("actor"),
                        row.getString("action"), row.getString("details")))
                .list();
    }

    private static Summary summary(ResultSet row) throws SQLException {
        return new Summary(
                row.getObject("screening_id", UUID.class),
                row.getString("end_to_end_id"),
                row.getBigDecimal("amount").stripTrailingZeros(),
                row.getString("currency"),
                row.getString("debtor_name"),
                row.getString("debtor_account_key"),
                row.getString("creditor_name"),
                row.getString("creditor_account_key"),
                Arrays.asList((String[]) row.getArray("rules").getArray()),
                Status.valueOf(row.getString("status")),
                instant(row, "screened_at"),
                row.getString("decided_by"),
                instant(row, "decided_at"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
