package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Duration;

/** Formatting for rule reasons shown to analysts. */
final class Amounts {

    private Amounts() {
    }

    static String format(BigDecimal amount, String currency) {
        return "%s %s".formatted(amount.stripTrailingZeros().toPlainString(), currency);
    }

    static String format(Duration window) {
        if (window.toSeconds() % 3600 == 0) {
            return window.toHours() + "h";
        }
        if (window.toSeconds() % 60 == 0) {
            return window.toMinutes() + "min";
        }
        return window.toSeconds() + "s";
    }
}
