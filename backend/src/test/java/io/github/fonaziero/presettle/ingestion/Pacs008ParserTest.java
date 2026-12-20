package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Pacs008ParserTest {

    private final Pacs008Parser parser = new Pacs008Parser();

    @Test
    void parsesTheFieldsTheRulesNeed() throws Exception {
        try (InputStream xml = getClass().getResourceAsStream("/pacs008/valid.xml")) {
            Payment payment = parser.parse(xml);

            assertEquals("MSG-20260929-0001", payment.messageId());
            assertEquals("E2E-20260929-0001", payment.endToEndId());
            assertEquals(new BigDecimal("1250.00"), payment.amount());
            assertEquals("USD", payment.currency());
            assertEquals("Alex Example", payment.debtorName());
            assertEquals(new Account("USABA:500000001", "100200300"), payment.debtorAccount());
            assertEquals("Sam Sample", payment.creditorName());
            assertEquals(new Account("USABA:500000002", "400500600"), payment.creditorAccount());
            assertEquals("USABA:500000001/100200300", payment.debtorAccount().key());
        }
    }

    @Test
    void normalizesBicAgentsAndIbanAccounts() throws Exception {
        String xml = validMessage()
                .replace("""
                        <ClrSysMmbId>
                                    <ClrSysId>
                                      <Cd>USABA</Cd>
                                    </ClrSysId>
                                    <MmbId>500000002</MmbId>
                                  </ClrSysMmbId>""", "<BICFI>BANKUS33XXX</BICFI>")
                .replace("""
                        <Othr>
                                    <Id>400500600</Id>
                                  </Othr>""", "<IBAN>DE89370400440532013000</IBAN>");

        Payment payment = parse(xml);

        assertEquals(new Account("BIC:BANKUS33XXX", "DE89370400440532013000"), payment.creditorAccount());
    }

    @Test
    void rejectsMessageWithMoreThanOneTransaction() throws Exception {
        String valid = validMessage();
        String transaction = valid.substring(valid.indexOf("<CdtTrfTxInf>"),
                valid.indexOf("</CdtTrfTxInf>") + "</CdtTrfTxInf>".length());
        String xml = valid
                .replace("<NbOfTxs>1</NbOfTxs>", "<NbOfTxs>2</NbOfTxs>")
                .replace(transaction, transaction + transaction);

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertTrue(error.getMessage().contains("one credit transfer per message"));
    }

    @Test
    void rejectsMessageWhoseNumberOfTransactionsDisagrees() throws Exception {
        String xml = validMessage().replace("<NbOfTxs>1</NbOfTxs>", "<NbOfTxs>2</NbOfTxs>");

        assertThrows(InvalidMessageException.class, () -> parse(xml));
    }

    @Test
    void rejectsMessageWithoutDebtorAccount() throws Exception {
        String valid = validMessage();
        String debtorAccount = valid.substring(valid.indexOf("<DbtrAcct>"),
                valid.indexOf("</DbtrAcct>") + "</DbtrAcct>".length());
        String xml = valid.replace(debtorAccount, "");

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertEquals("DbtrAcct is required for screening", error.getMessage());
    }

    @Test
    void rejectsMessageThatViolatesTheSchema() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08">
              <FIToFICstmrCdtTrf/>
            </Document>
            """;

        var error = assertThrows(InvalidMessageException.class, () -> parse(xml));

        assertTrue(error.getMessage().startsWith("Invalid pacs.008 message at line 3"));
    }

    @Test
    void rejectsMessageFromAnotherVersion() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.09"/>
            """;

        assertThrows(InvalidMessageException.class, () -> parse(xml));
    }

    private Payment parse(String xml) {
        return parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private String validMessage() throws IOException {
        try (InputStream xml = getClass().getResourceAsStream("/pacs008/valid.xml")) {
            return new String(xml.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
