package io.github.fonaziero.presettle.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;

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

    /**
     * Parses and validates one message.
     *
     * @throws InvalidMessageException if the message is not well-formed, violates the schema, or
     *                                 cannot be screened (see {@link #toPayment})
     */
    public Payment parse(InputStream xml) {
        return toPayment(unmarshal(xml).getFIToFICstmrCdtTrf());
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
