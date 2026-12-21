package io.github.fonaziero.presettle.ingestion;

import java.io.InputStream;
import java.net.URL;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import io.github.fonaziero.presettle.ingestion.head001.BusinessApplicationHeaderV02;
import io.github.fonaziero.presettle.ingestion.pacs008.AccountIdentification4Choice;
import io.github.fonaziero.presettle.ingestion.pacs008.BranchAndFinancialInstitutionIdentification6;
import io.github.fonaziero.presettle.ingestion.pacs008.CashAccount38;
import io.github.fonaziero.presettle.ingestion.pacs008.ClearingSystemIdentification2Choice;
import io.github.fonaziero.presettle.ingestion.pacs008.ClearingSystemMemberIdentification2;
import io.github.fonaziero.presettle.ingestion.pacs008.CreditTransferTransaction39;
import io.github.fonaziero.presettle.ingestion.pacs008.Document;
import io.github.fonaziero.presettle.ingestion.pacs008.FIToFICustomerCreditTransferV08;
import io.github.fonaziero.presettle.ingestion.pacs008.FinancialInstitutionIdentification18;
import io.github.fonaziero.presettle.ingestion.pacs008.GroupHeader93;
import io.github.fonaziero.presettle.rules.Account;
import io.github.fonaziero.presettle.rules.Payment;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

/**
 * Parses a {@code pacs.008.001.08} message, validating it against the official XSD and rejecting any DTD to
 * prevent XML External Entity (XXE) attacks (see ADR 0010).
 * <p>
 * The message is either the bare {@code Document}, or an envelope (any root element) holding a Business
 * Application Header {@code AppHdr} ({@code head.001.001.02}, validated against its own XSD) followed by the
 * {@code Document} (see ADR 0012).
 * <p>
 * Thread-safe: the {@link JAXBContext}s, the compiled {@link Schema}s and the {@link XMLInputFactory} are
 * shared, while an {@link Unmarshaller} and an {@link XMLStreamReader} are created per message.
 */
@Component
public class Pacs008Parser {

    static final String PACS008_NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08";
    static final String HEAD001_NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:head.001.001.02";
    static final String MESSAGE_DEFINITION = "pacs.008.001.08";

    private static final QName DOCUMENT = new QName(PACS008_NAMESPACE, "Document");
    private static final QName APP_HDR = new QName(HEAD001_NAMESPACE, "AppHdr");

    private final JAXBContext documentContext;
    private final Schema documentSchema;
    private final JAXBContext headerContext;
    private final Schema headerSchema;
    private final XMLInputFactory inputFactory;

    public Pacs008Parser() {
        try {
            this.documentContext = JAXBContext.newInstance(Document.class);
            this.documentSchema = loadSchema("/iso20022/pacs.008.001.08.xsd");
            this.headerContext = JAXBContext.newInstance(BusinessApplicationHeaderV02.class);
            this.headerSchema = loadSchema("/iso20022/head.001.001.02.xsd");
            this.inputFactory = secureInputFactory();
        } catch (JAXBException | SAXException e) {
            throw new IllegalStateException("Could not initialize the pacs.008 parser", e);
        }
    }

    /**
     * Parses and validates one message.
     *
     * @throws InvalidMessageException if the message is not well-formed, violates a schema, is not shaped as
     *                                 described above, or cannot be screened (see {@link #toPayment})
     */
    public Payment parse(InputStream xml) {
        XMLStreamReader reader = null;
        try {
            reader = inputFactory.createXMLStreamReader(xml);
            Document document = read(reader);
            return toPayment(document.getFIToFICstmrCdtTrf());
        } catch (XMLStreamException e) {
            throw new InvalidMessageException(describe(e));
        } finally {
            close(reader);
        }
    }

    /** Reads either form of the message, leaving the reader at the end of the document. */
    private Document read(XMLStreamReader reader) throws XMLStreamException {
        QName root = nextElement(reader, "a root element");
        if (DOCUMENT.equals(root)) {
            Document document = unmarshal(reader, documentContext, documentSchema, Document.class, "pacs.008");
            expectEndOfDocument(reader);
            return document;
        }
        if ("Document".equals(root.getLocalPart())) {
            throw new InvalidMessageException("Presettle accepts pacs.008.001.08, but this Document is in "
                    + "namespace " + root.getNamespaceURI());
        }
        if (APP_HDR.equals(root)) {
            throw new InvalidMessageException("The AppHdr must come in an envelope together with the Document");
        }
        reader.next(); // past the envelope's start tag
        if (!APP_HDR.equals(nextElement(reader, "AppHdr"))) {
            throw new InvalidMessageException(("Expected a pacs.008.001.08 Document, or an envelope with an "
                    + "AppHdr (head.001.001.02) followed by the Document, but found %s").formatted(root));
        }
        BusinessApplicationHeaderV02 header = unmarshal(reader, headerContext, headerSchema,
                BusinessApplicationHeaderV02.class, "Business Application Header");
        if (!MESSAGE_DEFINITION.equals(header.getMsgDefIdr())) {
            throw new InvalidMessageException("AppHdr MsgDefIdr must be %s, but is %s"
                    .formatted(MESSAGE_DEFINITION, header.getMsgDefIdr()));
        }
        // A copy or a (possible) duplicate is not a new payment: screening it would count it again in the
        // velocity rule and the payee history (ADR 0012).
        if (header.getCpyDplct() != null) {
            throw new InvalidMessageException("Presettle screens only original messages, but the AppHdr marks "
                    + "this one as a copy or duplicate (CpyDplct " + header.getCpyDplct().value() + ")");
        }
        if (Boolean.TRUE.equals(header.isPssblDplct())) {
            throw new InvalidMessageException("Presettle screens only original messages, but the AppHdr marks "
                    + "this one as a possible duplicate (PssblDplct true)");
        }
        if (!DOCUMENT.equals(nextElement(reader, "the Document after the AppHdr"))) {
            throw new InvalidMessageException(
                    "The envelope must hold a pacs.008.001.08 Document right after the AppHdr");
        }
        Document document = unmarshal(reader, documentContext, documentSchema, Document.class, "pacs.008");
        if (nextTag(reader) != XMLStreamConstants.END_ELEMENT) {
            throw new InvalidMessageException("The envelope must hold only the AppHdr and the Document");
        }
        reader.next(); // past the envelope's end tag
        expectEndOfDocument(reader);
        return document;
    }

    /**
     * Converts the generated model into the domain object, enforcing what the rules need beyond the
     * schema: exactly one transaction (so no transaction escapes screening) and both accounts.
     */
    private static Payment toPayment(FIToFICustomerCreditTransferV08 message) {
        GroupHeader93 header = message.getGrpHdr();
        List<CreditTransferTransaction39> transactions = message.getCdtTrfTxInf();
        if (transactions.size() != 1 || !"1".equals(header.getNbOfTxs())) {
            throw new InvalidMessageException(
                    "Presettle screens one credit transfer per message, but this message has %d (NbOfTxs %s)"
                            .formatted(transactions.size(), header.getNbOfTxs()));
        }
        CreditTransferTransaction39 transaction = transactions.getFirst();
        return new Payment(
                header.getMsgId(),
                transaction.getPmtId().getEndToEndId(),
                transaction.getIntrBkSttlmAmt().getValue(),
                transaction.getIntrBkSttlmAmt().getCcy(),
                transaction.getDbtr().getNm(),
                account("DbtrAcct", transaction.getDbtrAcct(), "DbtrAgt", transaction.getDbtrAgt()),
                transaction.getCdtr().getNm(),
                account("CdtrAcct", transaction.getCdtrAcct(), "CdtrAgt", transaction.getCdtrAgt()));
    }

    private static Account account(String accountElement, CashAccount38 account,
            String agentElement, BranchAndFinancialInstitutionIdentification6 agent) {
        if (account == null) {
            throw new InvalidMessageException(accountElement + " is required for screening");
        }
        AccountIdentification4Choice id = account.getId();
        String accountId = id.getIBAN() != null ? id.getIBAN() : id.getOthr().getId();
        return new Account(agentId(agentElement, agent.getFinInstnId()), accountId);
    }

    /** Normalizes an agent identifier, prefixed with its scheme so different schemes never collide. */
    private static String agentId(String element, FinancialInstitutionIdentification18 institution) {
        if (institution.getClrSysMmbId() != null) {
            ClearingSystemMemberIdentification2 member = institution.getClrSysMmbId();
            ClearingSystemIdentification2Choice system = member.getClrSysId();
            String scheme = system == null ? "CLRSYS"
                    : system.getCd() != null ? system.getCd() : system.getPrtry();
            return scheme + ":" + member.getMmbId();
        }
        if (institution.getBICFI() != null) {
            return "BIC:" + institution.getBICFI();
        }
        if (institution.getLEI() != null) {
            return "LEI:" + institution.getLEI();
        }
        if (institution.getOthr() != null) {
            return "OTHR:" + institution.getOthr().getId();
        }
        throw new InvalidMessageException(
                element + " must identify the institution by clearing system member id, BIC, LEI or other id");
    }

    private static <T> T unmarshal(XMLStreamReader reader, JAXBContext context, Schema schema, Class<T> type,
            String what) {
        try {
            Unmarshaller unmarshaller = context.createUnmarshaller();
            unmarshaller.setSchema(schema);
            // Leaves the reader on the event right after this element's end tag.
            return unmarshaller.unmarshal(reader, type).getValue();
        } catch (JAXBException e) {
            throw new InvalidMessageException(describe(e, what));
        }
    }

    /**
     * Returns the first start tag from the reader's current event on, rejecting any DTD on the way; fails if
     * an end tag or the end of the input comes first.
     */
    private static QName nextElement(XMLStreamReader reader, String expected) throws XMLStreamException {
        if (nextTag(reader) != XMLStreamConstants.START_ELEMENT) {
            throw new InvalidMessageException("Expected " + expected + " in the message");
        }
        return reader.getName();
    }

    /**
     * Like {@link XMLStreamReader#nextTag()}, but starts from the current event (which the caller has not
     * consumed yet), also stops at the end of the document, and rejects a DTD: a pacs.008 message never
     * needs one, and refusing it blocks XXE and entity expansion.
     */
    private static int nextTag(XMLStreamReader reader) throws XMLStreamException {
        int event = reader.getEventType();
        while (true) {
            switch (event) {
                case XMLStreamConstants.START_ELEMENT, XMLStreamConstants.END_ELEMENT,
                        XMLStreamConstants.END_DOCUMENT -> {
                    return event;
                }
                case XMLStreamConstants.DTD -> throw new InvalidMessageException("DTDs are not allowed");
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.SPACE, XMLStreamConstants.CDATA -> {
                    if (!reader.isWhiteSpace()) {
                        throw new InvalidMessageException("Unexpected text outside the message elements");
                    }
                }
                case XMLStreamConstants.ENTITY_REFERENCE ->
                    throw new InvalidMessageException("Entity references are not allowed");
                default -> {
                    // the start of the document, comments and processing instructions carry nothing
                }
            }
            event = reader.next();
        }
    }

    private static void expectEndOfDocument(XMLStreamReader reader) throws XMLStreamException {
        if (nextTag(reader) != XMLStreamConstants.END_DOCUMENT) {
            throw new InvalidMessageException("Unexpected content after the message");
        }
    }

    private static Schema loadSchema(String resource) throws SAXException {
        URL xsd = Pacs008Parser.class.getResource(resource);
        if (xsd == null) {
            throw new IllegalStateException("Schema not found on the classpath: " + resource);
        }
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        // The XSDs are self-contained, so no external DTD or schema is ever fetched.
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory.newSchema(xsd);
    }

    private static XMLInputFactory secureInputFactory() {
        // The JDK's own implementation, configured once; it creates an independent reader per call.
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        return factory;
    }

    private static void close(XMLStreamReader reader) {
        if (reader != null) {
            try {
                reader.close();
            } catch (XMLStreamException e) {
                // nothing left to read
            }
        }
    }

    private static String describe(XMLStreamException e) {
        Location location = e.getLocation();
        if (location != null && location.getLineNumber() > 0) {
            return "Invalid pacs.008 message at line %d, column %d: %s".formatted(
                    location.getLineNumber(), location.getColumnNumber(), e.getMessage());
        }
        return "Invalid pacs.008 message";
    }

    /** Builds a client-facing description, pointing at the line and column when the parser gives one. */
    private static String describe(JAXBException e, String what) {
        Throwable cause = e.getLinkedException() != null ? e.getLinkedException() : e.getCause();
        if (cause instanceof SAXParseException parseError) {
            return "Invalid %s message at line %d, column %d: %s".formatted(what,
                    parseError.getLineNumber(), parseError.getColumnNumber(), parseError.getMessage());
        }
        if (cause instanceof XMLStreamException streamError) {
            return describe(streamError);
        }
        return "Invalid %s message".formatted(what);
    }
}
