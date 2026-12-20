package io.github.fonaziero.presettle.rules;

import java.util.Objects;

/**
 * An account at a financial institution.
 *
 * @param agent normalized identifier of the institution that holds the account, prefixed with its
 *              scheme, e.g. {@code USABA:500000001} (clearing system member) or {@code BIC:BANKUS33}
 * @param id    the account identifier as sent in the message (an IBAN or another identifier)
 */
public record Account(String agent, String id) {

    public Account {
        Objects.requireNonNull(agent, "agent");
        Objects.requireNonNull(id, "id");
    }

    /**
     * Key that identifies the account across payments, e.g. {@code USABA:500000001/100200300}.
     * Used for velocity, new payee and deny list checks (see ADR 0004).
     */
    public String key() {
        return agent + "/" + id;
    }
}
