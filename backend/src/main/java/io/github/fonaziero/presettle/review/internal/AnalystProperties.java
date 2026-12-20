package io.github.fonaziero.presettle.review.internal;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Analysts who can log in to the dashboard (ADR 0006), under {@code presettle.dashboard.analysts}.
 * Passwords are stored encoded with their algorithm prefix, e.g. {@code {bcrypt}$2a$10$...}.
 */
@ConfigurationProperties("presettle.dashboard")
record AnalystProperties(@DefaultValue List<Analyst> analysts) {

    record Analyst(String username, String password) {

        Analyst {
            if (username == null || username.isBlank()) {
                throw new IllegalArgumentException("presettle.dashboard.analysts[].username is required");
            }
            if (password == null || !password.startsWith("{")) {
                throw new IllegalArgumentException("presettle.dashboard.analysts[].password for '" + username
                        + "' must be an encoded password with its algorithm prefix, e.g. {bcrypt}$2a$10$...");
            }
        }
    }
}
