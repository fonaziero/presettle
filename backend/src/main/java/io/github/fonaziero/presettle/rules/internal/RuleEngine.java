package io.github.fonaziero.presettle.rules.internal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.rules.RuleHit;

/** Runs every configured rule and collects the hits. */
public class RuleEngine {

    private final List<Rule> rules;

    public RuleEngine(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    public List<RuleHit> evaluate(Payment payment, Instant now) {
        return rules.stream()
                .map(rule -> rule.evaluate(payment, now))
                .flatMap(Optional::stream)
                .toList();
    }
}
