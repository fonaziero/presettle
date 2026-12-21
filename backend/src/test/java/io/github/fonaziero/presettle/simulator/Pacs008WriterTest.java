package io.github.fonaziero.presettle.simulator;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;

import io.github.fonaziero.presettle.ingestion.Pacs008Parser;
import io.github.fonaziero.presettle.rules.Payment;
import io.github.fonaziero.presettle.simulator.SyntheticPayment.Party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Pacs008WriterTest {

    private final Pacs008Parser parser = new Pacs008Parser();
    private final SyntheticPayment payment = new SyntheticPayment("SIMTEST000001", new BigDecimal("123.45"),
            new Party("Alex & Sons <Example>", "500000001", "100200300"),
            new Party("Sam Sample", "500000002", "400500600"));

    @Test
    void writesAMessageTheParserAccepts() {
        Payment parsed = parse(Pacs008Writer.write(payment));

        assertEquals(new BigDecimal("123.45"), parsed.amount());
        assertEquals("Alex & Sons <Example>", parsed.debtorName());
        assertEquals(payment.creditor().accountKey(), parsed.creditorAccount().key());
    }

    @Test
    void keepsTheSecondsWhenTheyAreZero() {
        String xml = Pacs008Writer.write(payment, OffsetDateTime.parse("2026-12-20T23:51:00Z"));

        assertTrue(xml.contains("<CreDtTm>2026-12-20T23:51:00Z</CreDtTm>"), xml);
        parse(xml);
    }

    @Test
    void writesAnEnvelopedMessageTheParserAccepts() {
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-12-20T23:51:00Z");

        assertEquals(parse(Pacs008Writer.write(payment, createdAt)),
                parse(Pacs008Writer.writeEnveloped(payment, createdAt)));
    }

    private Payment parse(String xml) {
        return parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }
}
