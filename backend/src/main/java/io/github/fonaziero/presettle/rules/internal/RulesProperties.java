package io.github.fonaziero.presettle.rules.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import io.github.fonaziero.presettle.rules.Decision;

/**
 * Rule configuration under {@code presettle.rules}, loaded from {@code rules.yml} at startup
 * (ADR 0003). A rule whose section is missing or has {@code enabled: false} does not run.
 * Invalid configuration fails startup, so a typo never silently turns a rule off.
 * <p>
 * Amounts are compared as sent, in the payment's currency: v1 assumes a single currency.
 */
@ConfigurationProperties("presettle.rules")
public record RulesProperties(AmountLimit amountLimit, Velocity velocity, NewPayee newPayee, DenyList denyList) {

    public record AmountLimit(@DefaultValue("true") boolean enabled, BigDecimal threshold, Decision action) {
        public AmountLimit {
            if (enabled) {
                requirePositive(threshold, "amount-limit.threshold");
                requireRuleAction(action, "amount-limit.action");
            }
        }
    }

    public record Velocity(@DefaultValue("true") boolean enabled, Duration window, Integer maxCount,
            BigDecimal maxAmount, Decision action) {
        public Velocity {
            if (enabled) {
                if (window == null || window.isNegative() || window.isZero()) {
                    throw invalid("velocity.window", "must be a positive duration, e.g. 10m");
                }
                if (maxCount == null && maxAmount == null) {
                    throw invalid("velocity", "needs max-count, max-amount or both");
                }
                if (maxCount != null && maxCount < 1) {
                    throw invalid("velocity.max-count", "must be at least 1");
                }
                if (maxAmount != null) {
                    requirePositive(maxAmount, "velocity.max-amount");
                }
                requireRuleAction(action, "velocity.action");
            }
        }
    }

    public record NewPayee(@DefaultValue("true") boolean enabled, @DefaultValue("0") BigDecimal minAmount,
            Decision action) {
        public NewPayee {
            if (enabled) {
                if (minAmount.signum() < 0) {
                    throw invalid("new-payee.min-amount", "must not be negative");
                }
                requireRuleAction(action, "new-payee.action");
            }
        }
    }

    /** Entries are account keys: {@code <agent>/<account>}, e.g. {@code USABA:500000001/100200300}. */
    public record DenyList(@DefaultValue("true") boolean enabled, @DefaultValue List<String> accounts,
            Decision action) {
        public DenyList {
            if (enabled) {
                for (String account : accounts) {
                    if (account.isBlank() || !account.contains("/")) {
                        throw invalid("deny-list.accounts",
                                "entries must look like <agent>/<account>, e.g. USABA:500000001/100200300, not '"
                                        + account + "'");
                    }
                }
                requireRuleAction(action, "deny-list.action");
            }
        }
    }

    private static void requirePositive(BigDecimal value, String property) {
        if (value == null || value.signum() <= 0) {
            throw invalid(property, "must be a positive amount");
        }
    }

    private static void requireRuleAction(Decision action, String property) {
        if (action != Decision.REVIEW && action != Decision.BLOCK) {
            throw invalid(property, "must be REVIEW or BLOCK");
        }
    }

    private static IllegalArgumentException invalid(String property, String problem) {
        return new IllegalArgumentException("presettle.rules." + property + " " + problem);
    }
}
