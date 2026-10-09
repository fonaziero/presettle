package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Pacs008ParserTest {

    private final Pacs008Parser parser = new Pacs008Parser();

    @Test
    void parsesValidMessage() throws Exception {
        try (InputStream xml = getClass().getResourceAsStream("/pacs008/valid.xml")) {
            ParsedPayment payment = parser.parse(xml);

            assertEquals("Alex Example", payment.debtorName());
        }
    }

    @Test
    void rejectsMessageThatViolatesTheSchema() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08">
              <FIToFICstmrCdtTrf/>
            </Document>
            """;

        var error = assertThrows(InvalidMessageException.class,
            () -> parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));

        assertTrue(error.getMessage().startsWith("Invalid pacs.008 message at line 3"));
    }

    @Test
    void rejectsMessageFromAnotherVersion() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.09"/>
            """;

        assertThrows(InvalidMessageException.class,
            () -> parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
    }
}
