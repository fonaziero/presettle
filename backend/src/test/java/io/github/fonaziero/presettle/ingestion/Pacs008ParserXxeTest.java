package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Pacs008ParserXxeTest {

    @TempDir 
    Path tempDir; // pasta temporária criada pelo JUnit

    @Test 
    void rejectsExternalEntity() throws Exception {
        String marker = "XXE-MARKER-" + UUID.randomUUID();
        Path secret = tempDir.resolve("secret.txt");
        Files.writeString(secret, marker);

        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE Document [
            <!ENTITY xxe SYSTEM "%s">
            ]>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08">
            <FIToFICstmrCdtTrf>
                <GrpHdr>
                <MsgId>MSG-20260929-0001</MsgId>
                <CreDtTm>2026-09-29T10:15:00-04:00</CreDtTm>
                <NbOfTxs>1</NbOfTxs>
                <SttlmInf>
                    <SttlmMtd>CLRG</SttlmMtd>
                </SttlmInf>
                </GrpHdr>
                <CdtTrfTxInf>
                <PmtId>
                    <EndToEndId>E2E-20260929-0001</EndToEndId>
                </PmtId>
                <IntrBkSttlmAmt Ccy="USD">1250.00</IntrBkSttlmAmt>
                <ChrgBr>SLEV</ChrgBr>
                <Dbtr>
                    <Nm>&xxe;</Nm>
                </Dbtr>
                <DbtrAcct>
                    <Id>
                    <Othr>
                        <Id>100200300</Id>
                    </Othr>
                    </Id>
                </DbtrAcct>
                <DbtrAgt>
                    <FinInstnId>
                    <ClrSysMmbId>
                        <ClrSysId>
                        <Cd>USABA</Cd>
                        </ClrSysId>
                        <MmbId>500000001</MmbId>
                    </ClrSysMmbId>
                    </FinInstnId>
                </DbtrAgt>
                <CdtrAgt>
                    <FinInstnId>
                    <ClrSysMmbId>
                        <ClrSysId>
                        <Cd>USABA</Cd>
                        </ClrSysId>
                        <MmbId>500000002</MmbId>
                    </ClrSysMmbId>
                    </FinInstnId>
                </CdtrAgt>
                <Cdtr>
                    <Nm>Sam Sample</Nm>
                </Cdtr>
                <CdtrAcct>
                    <Id>
                    <Othr>
                        <Id>400500600</Id>
                    </Othr>
                    </Id>
                </CdtrAcct>
                </CdtTrfTxInf>
            </FIToFICstmrCdtTrf>
            </Document>
            """.formatted(secret.toUri());

        var parser = new Pacs008Parser();
        var error = assertThrows(InvalidMessageException.class,
            () -> parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));

        assertFalse(String.valueOf(error.getMessage()).contains(marker));
    }
}