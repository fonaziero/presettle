package io.github.fonaziero.presettle.ingestion;

import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * API clients allowed to call the screening API (ADR 0009), under {@code presettle.screening-api}.
 * Only the SHA-256 of each key is configured, never the key itself; generate both with
 * {@code scripts/generate-api-key.sh}. Several keys may share a client id, to rotate without downtime.
 *
 * <pre>
 * presettle:
 *   screening-api:
 *     keys:
 *       - client-id: core-banking
 *         sha256: 5f0c...  # 64 hex characters
 * </pre>
 */
@ConfigurationProperties("presettle.screening-api")
record ApiKeyProperties(@DefaultValue List<Key> keys) {

    private static final Pattern SHA256_HEX = Pattern.compile("[0-9a-fA-F]{64}");

    ApiKeyProperties {
        keys = List.copyOf(keys);
        Set<String> hashes = new HashSet<>();
        for (Key key : keys) {
            if (!hashes.add(key.sha256().toLowerCase())) {
                throw new IllegalArgumentException("presettle.screening-api.keys has the same key twice");
            }
        }
    }

    record Key(String clientId, String sha256) {

        Key {
            if (clientId == null || clientId.isBlank()) {
                throw new IllegalArgumentException("presettle.screening-api.keys[].client-id is required");
            }
            if (sha256 == null || !SHA256_HEX.matcher(sha256).matches()) {
                throw new IllegalArgumentException("presettle.screening-api.keys[].sha256 for client '"
                        + clientId + "' must be 64 hex characters (the hash, never the key itself)");
            }
        }

        byte[] hash() {
            return HexFormat.of().parseHex(sha256);
        }
    }
}
