package io.github.fonaziero.presettle.ingestion;

import java.io.InputStream;

import org.springframework.stereotype.Service;

import io.github.fonaziero.presettle.rules.Screening;
import io.github.fonaziero.presettle.rules.ScreeningService;

/**
 * Screens a raw {@code pacs.008} message: parses it, then hands it to the rules. Used by the HTTP API
 * and by the demo simulator, so both go through the same parsing and validation.
 */
@Service
public class ScreeningSubmission {

    private final Pacs008Parser parser;
    private final ScreeningService screenings;

    ScreeningSubmission(Pacs008Parser parser, ScreeningService screenings) {
        this.parser = parser;
        this.screenings = screenings;
    }

    /**
     * @throws InvalidMessageException if the message cannot be parsed or screened
     */
    public Screening submit(InputStream xml, String clientId) {
        // Parse outside the screening transaction, so the account lock is never held while parsing.
        return screenings.screen(parser.parse(xml), clientId);
    }
}
