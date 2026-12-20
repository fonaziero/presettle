package io.github.fonaziero.presettle.rules;

import java.util.Collection;

/** Outcome of a screening, in increasing order of severity. */
public enum Decision {
    ALLOW,
    REVIEW,
    BLOCK;

    /** The most severe action among the rules that fired; {@link #ALLOW} if none fired. */
    public static Decision mostSevere(Collection<RuleHit> hits) {
        return hits.stream()
                .map(RuleHit::action)
                .max(Enum::compareTo)
                .orElse(ALLOW);
    }
}
