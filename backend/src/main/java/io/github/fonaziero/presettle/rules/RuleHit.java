package io.github.fonaziero.presettle.rules;

import java.util.Objects;

/**
 * A rule that fired for a payment.
 *
 * @param rule   rule name, e.g. {@code VELOCITY}
 * @param action {@link Decision#REVIEW} or {@link Decision#BLOCK}
 * @param reason human-readable explanation for the analyst
 */
public record RuleHit(String rule, Decision action, String reason) {

    public RuleHit {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(reason, "reason");
        if (action != Decision.REVIEW && action != Decision.BLOCK) {
            throw new IllegalArgumentException("A rule hit must REVIEW or BLOCK, not " + action);
        }
    }
}
