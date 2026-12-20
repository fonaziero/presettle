package io.github.fonaziero.presettle.rules.internal;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the enabled rules from {@link RulesProperties}. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RulesProperties.class)
class RulesConfiguration {

    private static final Logger log = LoggerFactory.getLogger(RulesConfiguration.class);

    @Bean
    RuleEngine ruleEngine(RulesProperties properties, PaymentHistory history) {
        List<Rule> rules = new ArrayList<>();
        var denyList = properties.denyList();
        if (denyList != null && denyList.enabled()) {
            rules.add(new DenyListRule(new HashSet<>(denyList.accounts()), denyList.action()));
        }
        var amountLimit = properties.amountLimit();
        if (amountLimit != null && amountLimit.enabled()) {
            rules.add(new AmountLimitRule(amountLimit.threshold(), amountLimit.action()));
        }
        var newPayee = properties.newPayee();
        if (newPayee != null && newPayee.enabled()) {
            rules.add(new NewPayeeRule(history, newPayee.minAmount(), newPayee.action()));
        }
        var velocity = properties.velocity();
        if (velocity != null && velocity.enabled()) {
            rules.add(new VelocityRule(history, velocity.window(), velocity.maxCount(), velocity.maxAmount(),
                    velocity.action()));
        }
        log.info("Screening with {} rule(s): {}", rules.size(),
                rules.stream().map(rule -> rule.getClass().getSimpleName()).toList());
        return new RuleEngine(rules);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
