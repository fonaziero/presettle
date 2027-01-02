package io.github.fonaziero.presettle.rules.internal;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.RuleHit;
import io.github.fonaziero.presettle.rules.ScreeningCompleted;

@Component
public class ScreeningMetrics {

    private final MeterRegistry registry;
    private final Timer screeningDuration;

    private final Map<Decision, Counter> decisions =
            new EnumMap<>(Decision.class);

    ScreeningMetrics(MeterRegistry registry) {
        this.registry = registry;

        // Register the screening duration timer.
        this.screeningDuration = Timer.builder("presettle.screening.duration")
                .description("Time spent executing a payment screening")
                .register(registry);

        // Register counters for each screening decision.
        for (Decision decision : Decision.values()) {
            decisions.put(
                    decision,
                    Counter.builder("presettle.screenings")
                            .description("Committed screenings by decision")
                            .tag("decision", decision.name())
                            .register(registry)
            );
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onScreeningCompleted(ScreeningCompleted event) {

        decisions.get(event.decision()).increment();

        for (RuleHit hit : event.ruleHits()) {
            registry.counter(
                    "presettle.rule.hits",
                    "rule",
                    hit.rule()
            ).increment();
        }
    }

    public <T> T recordDuration(Supplier<T> operation) {
        return screeningDuration.record(operation);
    }
}
