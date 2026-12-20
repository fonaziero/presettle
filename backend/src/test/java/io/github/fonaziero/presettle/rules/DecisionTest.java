package io.github.fonaziero.presettle.rules;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DecisionTest {

    @Test
    void allowsWhenNoRuleFired() {
        assertEquals(Decision.ALLOW, Decision.mostSevere(List.of()));
    }

    @Test
    void takesTheMostSevereAction() {
        var hits = List.of(
                new RuleHit("A", Decision.REVIEW, "a"),
                new RuleHit("B", Decision.BLOCK, "b"),
                new RuleHit("C", Decision.REVIEW, "c"));

        assertEquals(Decision.BLOCK, Decision.mostSevere(hits));
    }

    @Test
    void ruleHitCannotAllow() {
        assertThrows(IllegalArgumentException.class, () -> new RuleHit("A", Decision.ALLOW, "a"));
    }
}
