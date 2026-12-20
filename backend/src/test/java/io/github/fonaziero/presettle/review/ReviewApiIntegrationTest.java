package io.github.fonaziero.presettle.review;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import io.github.fonaziero.presettle.TestcontainersConfiguration;
import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.Screening;
import io.github.fonaziero.presettle.rules.ScreeningService;

import static io.github.fonaziero.presettle.rules.TestPayments.payment;
import static io.github.fonaziero.presettle.rules.TestPayments.uniqueAccount;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "presettle.dashboard.analysts[0].username=ana",
        "presettle.dashboard.analysts[0].password={noop}test-password",
})
@Import(TestcontainersConfiguration.class)
class ReviewApiIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ScreeningService screenings;

    private CookieManager cookies;
    private HttpClient http;

    @BeforeEach
    void newBrowser() {
        cookies = new CookieManager();
        http = HttpClient.newBuilder().cookieHandler(cookies).build();
    }

    @Test
    void analystDecidesAHeldPayment() throws Exception {
        Screening held = holdForReview();
        login("ana", "test-password");

        String queue = get("/api/reviews?status=PENDING&size=100").body();
        assertTrue(queue.contains(held.id().toString()), queue);

        var decision = post("/api/reviews/" + held.id() + "/decision",
                "{\"outcome\":\"REJECT\",\"note\":\"Customer confirmed the payee is a scammer\"}");
        assertEquals(200, decision.statusCode(), decision.body());
        assertTrue(decision.body().contains("\"status\":\"REJECTED\""), decision.body());
        assertTrue(decision.body().contains("\"decidedBy\":\"ana\""), decision.body());
        assertTrue(decision.body().contains("CASE_OPENED") && decision.body().contains("\"action\":\"REJECTED\""),
                decision.body());

        var again = post("/api/reviews/" + held.id() + "/decision", "{\"outcome\":\"APPROVE\",\"note\":\"oops\"}");
        assertEquals(409, again.statusCode());
    }

    @Test
    void searchesTheHistory() throws Exception {
        Account creditor = uniqueAccount();
        Screening held = screenings.screen(payment("15000", uniqueAccount(), creditor), "test");
        login("ana", "test-password");

        String found = get("/api/reviews?q=" + creditor.id()).body();

        assertTrue(found.contains(held.id().toString()), found);
        assertTrue(found.contains("\"total\":1"), found);
        assertFalse(get("/api/reviews?q=no-such-payment-anywhere").body().contains("screeningId"));
    }

    @Test
    void requiresANote() throws Exception {
        Screening held = holdForReview();
        login("ana", "test-password");

        assertEquals(400, post("/api/reviews/" + held.id() + "/decision", "{\"outcome\":\"APPROVE\",\"note\":\" \"}")
                .statusCode());
    }

    @Test
    void refusesAnonymousAccess() throws Exception {
        assertEquals(401, get("/api/reviews").statusCode());
        assertTrue(get("/api/session").body().contains("\"authenticated\":false"));
    }

    @Test
    void refusesAWrongPassword() throws Exception {
        get("/api/session");
        assertEquals(401, form("/api/login", "username=ana&password=wrong").statusCode());
    }

    @Test
    void refusesAStateChangeWithoutTheCsrfToken() throws Exception {
        Screening held = holdForReview();
        login("ana", "test-password");

        var request = HttpRequest.newBuilder(uri("/api/reviews/" + held.id() + "/decision"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"outcome\":\"APPROVE\",\"note\":\"ok\"}"))
                .build();

        assertEquals(403, http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    private Screening holdForReview() {
        // Above the default 10,000 amount limit: REVIEW.
        Screening screening = screenings.screen(payment("15000", uniqueAccount(), uniqueAccount()), "test");
        assertEquals(Decision.REVIEW, screening.decision());
        return screening;
    }

    private void login(String username, String password) throws Exception {
        get("/api/session"); // receives the XSRF-TOKEN cookie
        assertEquals(204, form("/api/login", "username=" + username + "&password=" + password).statusCode());
        assertTrue(get("/api/session").body().contains("\"username\":\"" + username + "\""));
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> form(String path, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private String csrfToken() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue)
                .reduce((first, last) -> last)
                .orElseThrow(() -> new AssertionError("No XSRF-TOKEN cookie"));
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
