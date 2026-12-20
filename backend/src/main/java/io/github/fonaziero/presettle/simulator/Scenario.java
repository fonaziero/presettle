package io.github.fonaziero.presettle.simulator;

/** Traffic the simulator generates, with the decision the default rules ({@code rules.yml}) should reach. */
public enum Scenario {
    /** One everyday payment to one of the customer's usual payees. Expected: ALLOW. */
    NORMAL,
    /** Eight quick payments from one account, e.g. a taken-over account being drained. Expected: the last
     *  three REVIEW (velocity). */
    VELOCITY_BURST,
    /** A payment to a known money-mule account. Expected: BLOCK (deny list). */
    DENY_LISTED_PAYEE,
    /** A large first payment to an unknown payee, the shape of an authorized push payment scam.
     *  Expected: REVIEW (amount limit and new payee). */
    HIGH_VALUE_NEW_PAYEE
}
