package io.github.fonaziero.presettle.simulator;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import io.github.fonaziero.presettle.ingestion.InvalidMessageException;
import io.github.fonaziero.presettle.ingestion.ScreeningSubmission;
import io.github.fonaziero.presettle.rules.Screening;

/**
 * Feeds the demo: every interval, submits one scenario through the same path as the API. Mostly
 * normal traffic, with a fraud scenario about one time in six.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("presettle.simulator.enabled")
@EnableConfigurationProperties(SimulatorProperties.class)
@EnableScheduling
class SimulatorRunner {

    static final String CLIENT_ID = "simulator";
    private static final Logger log = LoggerFactory.getLogger(SimulatorRunner.class);

    private final ScreeningSubmission submission;
    private final SimulatorProperties properties;
    private final Random random = new Random();
    private final TrafficGenerator generator = new TrafficGenerator(random);
    private final AtomicInteger submitted = new AtomicInteger();

    SimulatorRunner(ScreeningSubmission submission, SimulatorProperties properties) {
        this.submission = submission;
        this.properties = properties;
        log.info("Simulator on: synthetic payments every {}, up to {}", properties.interval(),
                properties.maxPayments());
    }

    @Scheduled(fixedDelayString = "${presettle.simulator.interval:3s}", initialDelayString = "5s")
    void tick() {
        if (submitted.get() >= properties.maxPayments()) {
            return;
        }
        Scenario scenario = pick();
        for (SyntheticPayment payment : generator.generate(scenario)) {
            try {
                Screening screening = submission.submit(new ByteArrayInputStream(
                        Pacs008Writer.write(payment).getBytes(StandardCharsets.UTF_8)), CLIENT_ID);
                log.debug("{} {} {} -> {}", scenario, payment.id(), payment.amount(), screening.decision());
            } catch (InvalidMessageException e) {
                log.error("Simulator produced an invalid message ({}): {}", scenario, e.getMessage());
            }
            if (submitted.incrementAndGet() == properties.maxPayments()) {
                log.info("Simulator reached {} payments and stopped", properties.maxPayments());
                return;
            }
        }
    }

    private Scenario pick() {
        int roll = random.nextInt(18);
        return switch (roll) {
            case 0 -> Scenario.VELOCITY_BURST;
            case 1 -> Scenario.DENY_LISTED_PAYEE;
            case 2 -> Scenario.HIGH_VALUE_NEW_PAYEE;
            default -> Scenario.NORMAL;
        };
    }
}
