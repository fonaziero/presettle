package io.github.fonaziero.presettle.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.fonaziero.presettle.TestcontainersConfiguration;

import static io.github.fonaziero.presettle.rules.TestPayments.payment;
import static io.github.fonaziero.presettle.rules.TestPayments.uniqueAccount;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Screens payments against a real PostgreSQL. Only the velocity rule is on, so the concurrency test
 * measures nothing else.
 */
@SpringBootTest(properties = {
        "presettle.rules.deny-list.enabled=false",
        "presettle.rules.amount-limit.enabled=false",
        "presettle.rules.new-payee.enabled=false",
        "presettle.rules.velocity.window=1h",
        "presettle.rules.velocity.max-count=5",
        "presettle.rules.velocity.max-amount=",
})
@Import(TestcontainersConfiguration.class)
class ScreeningServiceIntegrationTest {

    @Autowired
    ScreeningService screenings;

    @Test
    void parallelScreeningsOfOneAccountCannotSlipPastTheVelocityLimit() throws Exception {
        Account debtor = uniqueAccount();
        int parallel = 20;
        List<Callable<Decision>> tasks = new ArrayList<>();
        for (int i = 0; i < parallel; i++) {
            tasks.add(() -> screenings.screen(payment("10", debtor, uniqueAccount()), "test").decision());
        }

        List<Decision> decisions = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(parallel)) {
            for (Future<Decision> result : executor.invokeAll(tasks)) {
                decisions.add(result.get());
            }
        }

        // ADR 0004: exactly max-count payments pass, however the screenings interleave.
        assertEquals(5, decisions.stream().filter(Decision.ALLOW::equals).count());
        assertEquals(15, decisions.stream().filter(Decision.REVIEW::equals).count());
    }

    @Test
    void storesTheScreeningSoTheNextOneSeesIt() {
        Account debtor = uniqueAccount();

        for (int i = 0; i < 5; i++) {
            assertEquals(Decision.ALLOW, screenings.screen(payment("10", debtor, uniqueAccount()), "test").decision());
        }
        Screening sixth = screenings.screen(payment("10", debtor, uniqueAccount()), "test");

        assertEquals(Decision.REVIEW, sixth.decision());
        assertEquals("VELOCITY", sixth.ruleHits().getFirst().rule());
    }
}
