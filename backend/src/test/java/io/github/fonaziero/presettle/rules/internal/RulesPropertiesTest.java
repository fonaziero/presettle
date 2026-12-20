package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.fonaziero.presettle.rules.Decision;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RulesPropertiesTest {

    @Test
    void rejectsAllowAsARuleAction() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> new RulesProperties.AmountLimit(true, BigDecimal.TEN, Decision.ALLOW));

        assertEquals("presettle.rules.amount-limit.action must be REVIEW or BLOCK", error.getMessage());
    }

    @Test
    void requiresAVelocityLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> new RulesProperties.Velocity(true, Duration.ofMinutes(10), null, null, Decision.REVIEW));
    }

    @Test
    void rejectsMalformedDenyListEntries() {
        assertThrows(IllegalArgumentException.class,
                () -> new RulesProperties.DenyList(true, List.of("100200300"), Decision.BLOCK));
    }

    @Test
    void doesNotValidateADisabledRule() {
        assertDoesNotThrow(() -> new RulesProperties.AmountLimit(false, null, null));
    }
}
