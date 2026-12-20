/**
 * Simulator module (demo only): generates synthetic {@code pacs.008} messages with predefined fraud
 * scenarios and normal traffic, and submits them through the ingestion module. Never uses real
 * customer data. Off unless {@code presettle.simulator.enabled=true}.
 * Module boundaries: see ADR 0005 and ADR 0011.
 */
package io.github.fonaziero.presettle.simulator;
