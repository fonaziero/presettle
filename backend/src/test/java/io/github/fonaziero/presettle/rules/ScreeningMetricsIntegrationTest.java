package io.github.fonaziero.presettle.rules;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.fonaziero.presettle.TestcontainersConfiguration;

import static io.github.fonaziero.presettle.rules.TestPayments.payment;
import static io.github.fonaziero.presettle.rules.TestPayments.uniqueAccount;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "presettle.metrics.password={noop}metrics-test-password",
                "presettle.dashboard.analysts[0].username=ana",
                "presettle.dashboard.analysts[0].password={noop}analyst-test-password",
                "presettle.rules.deny-list.enabled=true",
                "presettle.rules.deny-list.accounts[0]=USABA:500000099/990000001",
                "presettle.rules.deny-list.action=BLOCK",
                "presettle.rules.amount-limit.enabled=true",
                "presettle.rules.amount-limit.threshold=10000",
                "presettle.rules.amount-limit.action=REVIEW",
                "presettle.rules.new-payee.enabled=true",
                "presettle.rules.new-payee.min-amount=1000",
                "presettle.rules.new-payee.action=REVIEW",
                "presettle.rules.velocity.enabled=true",
                "presettle.rules.velocity.window=1h",
                "presettle.rules.velocity.max-count=1",
                "presettle.rules.velocity.max-amount=",
                "presettle.rules.velocity.action=REVIEW"
        }
)
@Import(TestcontainersConfiguration.class)
class ScreeningMetricsIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ScreeningService screenings;

    @Autowired
    MeterRegistry registry;

    @Autowired
    PlatformTransactionManager transactionManager;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void recordsScreeningDecisionsRuleHitsAndDuration() throws Exception {

        double allowBefore = decisionCount(Decision.ALLOW);
        double reviewBefore = decisionCount(Decision.REVIEW);
        double blockBefore = decisionCount(Decision.BLOCK);

        long timerBefore = registry
                .get("presettle.screening.duration")
                .timer()
                .count();

        List<String> rules = List.of(
                "AMOUNT_LIMIT", "NEW_PAYEE", "DENY_LIST", "VELOCITY"
        );

        Map<String, Double> ruleCountsBefore = new HashMap<>();

        for (String rule : rules) {
            ruleCountsBefore.put(rule, ruleCount(rule));
        }

        Account debtor = uniqueAccount();

        assertEquals(Decision.ALLOW,
                screenings.screen(
                        payment("10", debtor, uniqueAccount()),
                        "test"
                ).decision());

        assertEquals(Decision.REVIEW,
                screenings.screen(
                        payment("10", debtor, uniqueAccount()),
                        "test"
                ).decision());

        assertEquals(Decision.REVIEW,
                screenings.screen(
                        payment("15000", uniqueAccount(), uniqueAccount()),
                        "test"
                ).decision());

        Account blockedAccount =
                new Account("USABA:500000099", "990000001");

        assertEquals(Decision.BLOCK,
                screenings.screen(
                        payment("10", uniqueAccount(), blockedAccount),
                        "test"
                ).decision());

        assertEquals(allowBefore + 1, decisionCount(Decision.ALLOW));
        assertEquals(reviewBefore + 2, decisionCount(Decision.REVIEW));
        assertEquals(blockBefore + 1, decisionCount(Decision.BLOCK));

        for (String rule : rules) {
            assertEquals(ruleCountsBefore.get(rule) + 1,
                    ruleCount(rule), rule);
        }

        assertEquals(timerBefore + 4,
                registry.get("presettle.screening.duration")
                        .timer().count());

        var response = get(
                "/actuator/prometheus",
                "prometheus:metrics-test-password"
        );

        assertEquals(200, response.statusCode(), response.body());

        assertTrue(response.body().contains("presettle_screenings_total"));
        assertTrue(response.body().contains("presettle_rule_hits_total"));
        assertTrue(response.body().contains(
                "presettle_screening_duration_seconds_count"));
    }

    @Test
    void doesNotCountRolledBackScreening() {

        double reviewBefore = decisionCount(Decision.REVIEW);
        double amountLimitBefore = ruleCount("AMOUNT_LIMIT");

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    screenings.screen(
                            payment("15000", uniqueAccount(), uniqueAccount()),
                            "test"
                    );

                    status.setRollbackOnly();
                });

        assertEquals(reviewBefore, decisionCount(Decision.REVIEW));
        assertEquals(amountLimitBefore, ruleCount("AMOUNT_LIMIT"));
    }

    @Test
    void refusesAnonymousMetricsAccess() throws Exception {
        assertEquals(401,
                get("/actuator/prometheus", null).statusCode());
    }

    @Test
    void refusesWrongMetricsPassword() throws Exception {
        assertEquals(401,
                get("/actuator/prometheus",
                        "prometheus:wrong").statusCode());
    }

    @Test
    void refusesAnalystCredentialsForMetrics() throws Exception {
        assertEquals(401,
                get("/actuator/prometheus",
                        "ana:analyst-test-password").statusCode());
    }

    @Test
    void metricsCredentialsDoNotAuthorizeDashboard() throws Exception {
        assertEquals(401,
                get("/api/reviews",
                        "prometheus:metrics-test-password").statusCode());
    }

    @Test
    void healthEndpointRemainsPublic() throws Exception {
        assertEquals(200,
                get("/actuator/health", null).statusCode());
    }

    private double decisionCount(Decision decision) {
        return registry.get("presettle.screenings")
                .tag("decision", decision.name())
                .counter()
                .count();
    }

    private double ruleCount(String rule) {
        var counter = registry.find("presettle.rule.hits")
                .tag("rule", rule)
                .counter();

        return counter == null ? 0 : counter.count();
    }

    private HttpResponse<String> get(String path, String credentials)
            throws Exception {

        var request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + path));

        if (credentials != null) {
            String encoded = Base64.getEncoder().encodeToString(
                    credentials.getBytes(StandardCharsets.UTF_8));

            request.header("Authorization", "Basic " + encoded);
        }

        return http.send(request.GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
