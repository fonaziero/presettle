package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Business Application Header envelope (ADR 0012). */
class Pacs008EnvelopeTest {

    private static final String DOCUMENT_OPEN = "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08\">";

    private final Pacs008Parser parser = new Pacs008Parser();

    @Test
    void parsesAnEnvelopedMessageLikeTheBareDocument() throws Exception {
        Payment enveloped = parse(resource("/pacs008/enveloped.xml"));
        Payment bare = parse(resource("/pacs008/valid.xml"));

        assertEquals(bare, enveloped);
        assertEquals(new Account("USABA:500000001", "100200300"), enveloped.debtorAccount());
    }

    @Test
    void acceptsAnyEnvelopeElement() throws Exception {
        String xml = envelope()
                .replace("<BusinessMessage xmlns=\"urn:example:payment-system:envelope\">", "<Message>")
                .replace("</BusinessMessage>", "</Message>");

        assertEquals("E2E-20260929-0001", parse(xml).endToEndId());
    }

    @Test
    void rejectsAHeaderForAnotherMessage() throws Exception {
        String xml = envelope().replace("<MsgDefIdr>pacs.008.001.08</MsgDefIdr>", "<MsgDefIdr>pacs.009.001.08</MsgDefIdr>");

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertEquals("AppHdr MsgDefIdr must be pacs.008.001.08, but is pacs.009.001.08", error.getMessage());
    }

    @Test
    void rejectsAHeaderThatViolatesItsSchema() throws Exception {
        String xml = envelope().replaceAll("(?s)<BizMsgIdr>.*?</BizMsgIdr>", "");

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertTrue(error.getMessage().startsWith("Invalid Business Application Header message at line"),
                error.getMessage());
    }

    @Test
    void rejectsTheDocumentBeforeTheHeader() throws Exception {
        String xml = envelope();
        String header = xml.substring(xml.indexOf("<AppHdr"), xml.indexOf("</AppHdr>") + "</AppHdr>".length());
        String swapped = xml.replace(header, "").replace("</BusinessMessage>", header + "\n</BusinessMessage>");

        assertThrows(InvalidMessageException.class, () -> parse(swapped));
    }

    @Test
    void rejectsAnEnvelopeWithoutTheDocument() throws Exception {
        String xml = envelope();
        String document = xml.substring(xml.indexOf(DOCUMENT_OPEN), xml.indexOf("</Document>") + "</Document>".length());

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml.replace(document, "")));

        assertEquals("Expected the Document after the AppHdr in the message", error.getMessage());
    }

    @Test
    void rejectsAnEnvelopeWithMoreThanTheHeaderAndTheDocument() throws Exception {
        String xml = envelope().replace("</BusinessMessage>", "<Extra/>\n</BusinessMessage>");

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertEquals("The envelope must hold only the AppHdr and the Document", error.getMessage());
    }

    @Test
    void rejectsAHeaderWithoutAnEnvelope() throws Exception {
        var error = assertThrows(InvalidMessageException.class, () -> parse(resource("/head001/apphdr.xml")));

        assertEquals("The AppHdr must come in an envelope together with the Document", error.getMessage());
    }

    @Test
    void rejectsADtdInTheEnvelope() throws Exception {
        String xml = envelope().replace("<BusinessMessage",
                "<!DOCTYPE BusinessMessage [<!ENTITY x \"expanded\">]>\n<BusinessMessage");

        assertThrows(InvalidMessageException.class, () -> parse(xml));
    }

    @Test
    void namesTheNamespaceOfADocumentFromAnotherVersion() {
        String xml = "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pacs.008.001.09\"/>";

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertTrue(error.getMessage().contains("pacs.008.001.09"), error.getMessage());
    }

    @Test
    void parsesBothFormsFromManyThreadsAtOnce() throws Exception {
        String enveloped = envelope();
        String bare = resource("/pacs008/valid.xml");
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var results = executor.invokeAll(java.util.stream.IntStream.range(0, 400)
                    .<java.util.concurrent.Callable<Payment>>mapToObj(i -> () -> parse(i % 2 == 0 ? bare : enveloped))
                    .toList());
            for (var result : results) {
                assertEquals("E2E-20260929-0001", result.get().endToEndId());
            }
        }
    }

    private Payment parse(String xml) {
        return parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private String envelope() throws IOException {
        return resource("/pacs008/enveloped.xml");
    }

    private String resource(String name) throws IOException {
        try (InputStream xml = getClass().getResourceAsStream(name)) {
            return new String(xml.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
