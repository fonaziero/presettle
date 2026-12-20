package io.github.fonaziero.presettle.simulator;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled     run the simulator (demo only)
 * @param interval    pause between scenarios
 * @param maxPayments stop after this many payments, so a forgotten demo does not grow forever
 */
@ConfigurationProperties("presettle.simulator")
record SimulatorProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("3s") Duration interval,
        @DefaultValue("1000") int maxPayments) {
}
