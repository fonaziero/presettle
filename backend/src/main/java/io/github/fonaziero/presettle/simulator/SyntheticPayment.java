package io.github.fonaziero.presettle.simulator;

import java.math.BigDecimal;

/** A synthetic payment to render as {@code pacs.008}. Agents are ABA routing numbers (USABA). */
public record SyntheticPayment(String id, BigDecimal amount, Party debtor, Party creditor) {

    public record Party(String name, String routingNumber, String account) {

        /** The account key Presettle derives for this party, e.g. {@code USABA:500000001/100200300}. */
        public String accountKey() {
            return "USABA:" + routingNumber + "/" + account;
        }
    }
}
