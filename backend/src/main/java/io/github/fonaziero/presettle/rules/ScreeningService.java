package io.github.fonaziero.presettle.rules;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.fonaziero.presettle.rules.internal.RuleEngine;
import io.github.fonaziero.presettle.rules.internal.ScreeningMetrics;
import io.github.fonaziero.presettle.rules.internal.ScreeningRepository;

/**
 * Screens a payment against the configured rules and stores the result.
 * <p>
 * Each screening runs in one transaction that first takes an advisory lock on the debtor account,
 * so parallel screenings of the same account are serialized and cannot slip past the velocity limit
 * (see ADR 0004). Screenings of different accounts run in parallel.
 */
@Service
public class ScreeningService {

    private final ScreeningRepository repository;
    private final RuleEngine engine;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final ScreeningMetrics metrics;

    ScreeningService(ScreeningRepository repository, RuleEngine engine,
            ApplicationEventPublisher events, Clock clock, ScreeningMetrics metrics) {
        this.repository = repository;
        this.engine = engine;
        this.events = events;
        this.clock = clock;
        this.metrics = metrics;
    }

    /**
     * @param payment  the payment to screen
     * @param clientId the API client that sent it, recorded for the audit trail (ADR 0009)
     */
    @Transactional
    public Screening screen(Payment payment, String clientId) {
        return metrics.recordDuration(() -> screenPayment(payment, clientId));
    }

    private Screening screenPayment(Payment payment, String clientId) {
        repository.lockAccount(payment.debtorAccount().key());
        // Read the clock only after the lock is held, so screenings of the same account are stored in
        // the order they were serialized and each one sees all earlier ones in its velocity window.
        // PostgreSQL stores microseconds.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);

        List<RuleHit> hits = engine.evaluate(payment, now);
        Decision decision = Decision.mostSevere(hits);
        UUID id = UUID.randomUUID();

        repository.insert(id, clientId, payment, decision, hits, now);
        events.publishEvent(new ScreeningCompleted(id, clientId, payment, decision, hits, now));
        return new Screening(id, decision, hits, now);
    }
}
