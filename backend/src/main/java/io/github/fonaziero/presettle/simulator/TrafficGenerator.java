package io.github.fonaziero.presettle.simulator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

import io.github.fonaziero.presettle.simulator.SyntheticPayment.Party;

/**
 * Generates synthetic payments for each {@link Scenario}. Customers bank at a demo credit union
 * (routing number 500000001); every name and account is made up.
 * <p>
 * Normal traffic is shaped to pass the default rules: amounts stay under the new-payee minimum, and
 * 200 customers spread the volume so no account nears the velocity limit.
 */
public class TrafficGenerator {

    static final String CREDIT_UNION = "500000001";
    static final Party MULE = new Party("Quick Cash Holdings", "500000099", "990000001");

    private static final int CUSTOMERS = 200;
    private static final int USUAL_PAYEES = 3;
    private static final String[] FIRST = {"Alex", "Sam", "Jordan", "Taylor", "Casey", "Riley", "Morgan", "Jamie",
            "Avery", "Quinn", "Drew", "Robin", "Parker", "Reese", "Skyler", "Emerson"};
    private static final String[] LAST = {"Example", "Sample", "Placeholder", "Testwood", "Demo", "Fictional",
            "Mockford", "Synthetic", "Madeup", "Notreal", "Specimen", "Dummy", "Invented"};
    private static final String[] PAYEES = {"City Utilities", "Green Valley Rent", "Northside Grocery",
            "Metro Phone Co", "Lakeside Daycare", "River Insurance", "Hilltop Gym", "Sunrise Auto Loans"};

    private final Random random;
    private final AtomicLong sequence = new AtomicLong();
    private final String runId;

    public TrafficGenerator(Random random) {
        this.random = random;
        this.runId = Long.toString(System.currentTimeMillis() % 100_000_000L, 36).toUpperCase();
    }

    public List<SyntheticPayment> generate(Scenario scenario) {
        Party customer = customer(random.nextInt(CUSTOMERS));
        return switch (scenario) {
            case NORMAL -> List.of(payment(amount(20, 900), customer,
                    usualPayee(customer, random.nextInt(USUAL_PAYEES))));
            case VELOCITY_BURST -> {
                List<SyntheticPayment> burst = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    burst.add(payment(amount(150, 450), customer, usualPayee(customer, i % USUAL_PAYEES)));
                }
                yield burst;
            }
            case DENY_LISTED_PAYEE -> List.of(payment(amount(500, 4000), customer, MULE));
            case HIGH_VALUE_NEW_PAYEE -> List.of(payment(amount(12_000, 40_000), customer, newPayee()));
        };
    }

    static Party customer(int index) {
        return new Party(FIRST[index % FIRST.length] + " " + LAST[index % LAST.length],
                CREDIT_UNION, "1002%05d".formatted(index));
    }

    private static Party usualPayee(Party customer, int which) {
        int index = Math.floorMod((customer.account() + which).hashCode(), 1000);
        return new Party(PAYEES[index % PAYEES.length], "50000" + (2000 + index % 50), "4005%05d".formatted(index));
    }

    private Party newPayee() {
        return new Party(FIRST[random.nextInt(FIRST.length)] + " " + LAST[random.nextInt(LAST.length)],
                "50000" + (3000 + random.nextInt(900)), "7%08d".formatted(random.nextInt(100_000_000)));
    }

    private SyntheticPayment payment(BigDecimal amount, Party debtor, Party creditor) {
        // MsgId and EndToEndId are Max35Text: "SIM" + run id + sequence stays well under.
        String id = "SIM%s%06d".formatted(runId, sequence.incrementAndGet());
        return new SyntheticPayment(id, amount, debtor, creditor);
    }

    private BigDecimal amount(int min, int max) {
        return BigDecimal.valueOf(min + random.nextDouble() * (max - min)).setScale(2, RoundingMode.HALF_UP);
    }
}
