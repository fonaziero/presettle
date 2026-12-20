package io.github.fonaziero.presettle.review.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Shapes returned by the dashboard API. */
final class ReviewModels {

    private ReviewModels() {
    }

    enum Status { PENDING, APPROVED, REJECTED }

    enum Outcome {
        APPROVE(Status.APPROVED), REJECT(Status.REJECTED);

        final Status status;

        Outcome(Status status) {
            this.status = status;
        }
    }

    record Summary(UUID screeningId, String endToEndId, BigDecimal amount, String currency,
            String debtorName, String debtorAccount, String creditorName, String creditorAccount,
            List<String> rules, Status status, Instant screenedAt, String decidedBy, Instant decidedAt) {
    }

    record Detail(Summary summary, String clientId, String messageId, String note,
            List<Hit> ruleHits, List<AuditEvent> auditTrail) {
    }

    record Hit(String rule, String action, String reason) {
    }

    record AuditEvent(Instant occurredAt, String actor, String action, String details) {
    }

    record Page<T>(List<T> items, long total, int page, int size) {
    }

    record DecisionRequest(Outcome outcome, String note) {
    }
}
