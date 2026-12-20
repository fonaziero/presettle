package io.github.fonaziero.presettle.simulator;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.fonaziero.presettle.TestcontainersConfiguration;
import io.github.fonaziero.presettle.ingestion.ScreeningSubmission;
import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.RuleHit;
import io.github.fonaziero.presettle.rules.Screening;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each simulator scenario, screened with the default rules (rules.yml), reaches the expected decision. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ScenarioIntegrationTest {

    @Autowired
    ScreeningSubmission submission;

    private final TrafficGenerator generator = new TrafficGenerator(new Random(42));

    @Test
    void normalTrafficIsAllowed() {
        for (int i = 0; i < 20; i++) {
            Screening screening = screen(generator.generate(Scenario.NORMAL)).getFirst();
            assertEquals(Decision.ALLOW, screening.decision(), screening.ruleHits().toString());
        }
    }

    @Test
    void velocityBurstIsHeldForReview() {
        List<Screening> burst = screen(generator.generate(Scenario.VELOCITY_BURST));

        assertEquals(8, burst.size());
        for (Screening late : burst.subList(5, 8)) {
            assertEquals(Decision.REVIEW, late.decision());
            assertTrue(rules(late).contains("VELOCITY"), rules(late).toString());
        }
    }

    @Test
    void denyListedPayeeIsBlocked() {
        Screening screening = screen(generator.generate(Scenario.DENY_LISTED_PAYEE)).getFirst();

        assertEquals(Decision.BLOCK, screening.decision());
        assertTrue(rules(screening).contains("DENY_LIST"));
    }

    @Test
    void highValuePaymentToNewPayeeIsHeldForReview() {
        Screening screening = screen(generator.generate(Scenario.HIGH_VALUE_NEW_PAYEE)).getFirst();

        assertEquals(Decision.REVIEW, screening.decision());
        assertTrue(rules(screening).containsAll(List.of("AMOUNT_LIMIT", "NEW_PAYEE")), rules(screening).toString());
    }

    private List<Screening> screen(List<SyntheticPayment> payments) {
        return payments.stream()
                .map(payment -> submission.submit(new ByteArrayInputStream(
                        Pacs008Writer.write(payment).getBytes(StandardCharsets.UTF_8)), "test"))
                .toList();
    }

    private static List<String> rules(Screening screening) {
        return screening.ruleHits().stream().map(RuleHit::rule).toList();
    }
}
