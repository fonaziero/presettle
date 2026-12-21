package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import io.github.fonaziero.presettle.ingestion.head001.BusinessApplicationHeaderV02;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.Unmarshaller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks that the committed head.001.001.02 schema compiles and that the classes generated from it read a
 * Business Application Header, with the same secure XML settings as {@link Pacs008Parser}. The parser does
 * not accept the envelope yet: that waits on ADR 0012.
 */
class Head001SchemaTest {

    private static JAXBContext context;
    private static Schema schema;

    @BeforeAll
    static void loadSchema() throws Exception {
        context = JAXBContext.newInstance(BusinessApplicationHeaderV02.class);
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        schema = factory.newSchema(Head001SchemaTest.class.getResource("/iso20022/head.001.001.02.xsd"));
    }

    @Test
    void readsTheFieldsOfAValidHeader() throws Exception {
        try (InputStream xml = getClass().getResourceAsStream("/head001/apphdr.xml")) {
            BusinessApplicationHeaderV02 header = unmarshal(xml);

            assertEquals("MSG-20260929-0001", header.getBizMsgIdr());
            assertEquals("pacs.008.001.08", header.getMsgDefIdr());
            assertEquals("500000001", header.getFr().getFIId().getFinInstnId().getClrSysMmbId().getMmbId());
            assertEquals("500000002", header.getTo().getFIId().getFinInstnId().getClrSysMmbId().getMmbId());
            assertNull(header.getCpyDplct());
        }
    }

    @Test
    void rejectsAHeaderThatViolatesTheSchema() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <AppHdr xmlns="urn:iso:std:iso:20022:tech:xsd:head.001.001.02">
              <BizMsgIdr>MSG-1</BizMsgIdr>
            </AppHdr>
            """;

        assertThrows(UnmarshalException.class,
                () -> unmarshal(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
    }

    private static BusinessApplicationHeaderV02 unmarshal(InputStream xml) throws Exception {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        XMLReader reader = factory.newSAXParser().getXMLReader();
        Unmarshaller unmarshaller = context.createUnmarshaller();
        unmarshaller.setSchema(schema);
        return unmarshaller.unmarshal(new SAXSource(reader, new InputSource(xml)), BusinessApplicationHeaderV02.class)
                .getValue();
    }
}
