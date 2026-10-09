package io.github.fonaziero.presettle.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;

import io.github.fonaziero.presettle.ingestion.pacs008.Document;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

/**
 * Parses a {@code pacs.008.001.08} {@code Document}, validating it against the official XSD and
 * rejecting any DTD to prevent XML External Entity (XXE) attacks (see ADR 0010).
 * <p>
 * Thread-safe: the {@link JAXBContext} and the compiled {@link Schema} are shared, while an
 * {@link Unmarshaller} and an {@link XMLReader} are created per message.
 */
@Component
public class Pacs008Parser {

    private static final String SCHEMA_RESOURCE = "/iso20022/pacs.008.001.08.xsd";

    private final JAXBContext context;
    private final Schema schema;
    private final SAXParserFactory saxParserFactory;

    public Pacs008Parser() {
        try {
            this.context = JAXBContext.newInstance(Document.class);
            this.schema = loadSchema();
            this.saxParserFactory = secureSaxParserFactory();
        } catch (JAXBException | SAXException | ParserConfigurationException e) {
            throw new IllegalStateException("Could not initialize the pacs.008 parser", e);
        }
    }

    public ParsedPayment parse(InputStream xml) {
        Document document = unmarshal(xml);
        var transaction = document.getFIToFICstmrCdtTrf().getCdtTrfTxInf().getFirst();
        return new ParsedPayment(transaction.getDbtr().getNm());
    }

    private Document unmarshal(InputStream xml) {
        try {
            XMLReader reader = saxParserFactory.newSAXParser().getXMLReader();
            Unmarshaller unmarshaller = context.createUnmarshaller();
            unmarshaller.setSchema(schema);
            return unmarshaller.unmarshal(new SAXSource(reader, new InputSource(xml)), Document.class)
                    .getValue();
        } catch (JAXBException e) {
            throw new InvalidMessageException(describe(e));
        } catch (SAXException | ParserConfigurationException e) {
            throw new IllegalStateException("Could not create an XML reader", e);
        }
    }

    private static Schema loadSchema() throws SAXException {
        URL xsd = Pacs008Parser.class.getResource(SCHEMA_RESOURCE);
        if (xsd == null) {
            throw new IllegalStateException("Schema not found on the classpath: " + SCHEMA_RESOURCE);
        }
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        // The XSD is self-contained, so no external DTD or schema is ever fetched.
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory.newSchema(xsd);
    }

    private static SAXParserFactory secureSaxParserFactory()
            throws SAXException, ParserConfigurationException {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setXIncludeAware(false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        // A pacs.008 message never needs a DTD; rejecting any DOCTYPE blocks XXE and entity expansion.
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return factory;
    }

    /** Builds a client-facing description, pointing at the line and column when the parser gives one. */
    private static String describe(JAXBException e) {
        Throwable cause = e.getLinkedException() != null ? e.getLinkedException() : e.getCause();
        if (cause instanceof SAXParseException parseError) {
            return "Invalid pacs.008 message at line %d, column %d: %s".formatted(
                    parseError.getLineNumber(), parseError.getColumnNumber(), parseError.getMessage());
        }
        if (cause instanceof IOException) {
            return "Could not read the pacs.008 message";
        }
        return "Invalid pacs.008 message";
    }
}
