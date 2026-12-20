package io.github.fonaziero.presettle.rules;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An outbound credit transfer to screen: the fields of a {@code pacs.008} message the rules need.
 *
 * @param messageId    {@code GrpHdr/MsgId}
 * @param endToEndId   {@code CdtTrfTxInf/PmtId/EndToEndId}
 * @param amount       {@code IntrBkSttlmAmt}
 * @param currency     ISO 4217 code of {@code IntrBkSttlmAmt}
 * @param debtorName   {@code Dbtr/Nm}; may be {@code null}, the schema makes it optional
 * @param debtorAccount  {@code DbtrAcct} held at {@code DbtrAgt}
 * @param creditorName {@code Cdtr/Nm}; may be {@code null}
 * @param creditorAccount {@code CdtrAcct} held at {@code CdtrAgt}
 */
public record Payment(
        String messageId,
        String endToEndId,
        BigDecimal amount,
        String currency,
        String debtorName,
        Account debtorAccount,
        String creditorName,
        Account creditorAccount) {

    public Payment {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(endToEndId, "endToEndId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(debtorAccount, "debtorAccount");
        Objects.requireNonNull(creditorAccount, "creditorAccount");
    }
}
