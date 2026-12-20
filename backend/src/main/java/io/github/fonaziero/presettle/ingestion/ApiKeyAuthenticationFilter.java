package io.github.fonaziero.presettle.ingestion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates a screening API client by the {@code X-API-Key} header (ADR 0009). The key is hashed
 * and compared against every configured hash in constant time; the key itself is never logged or
 * stored. Requests without a valid key stay unauthenticated and are refused with 401 by the chain.
 */
class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String HEADER = "X-API-Key";

    private final List<ApiKeyProperties.Key> keys;
    private final List<byte[]> hashes;
    private final SecurityContextHolderStrategy contexts = SecurityContextHolder.getContextHolderStrategy();

    ApiKeyAuthenticationFilter(ApiKeyProperties properties) {
        this.keys = properties.keys();
        this.hashes = keys.stream().map(ApiKeyProperties.Key::hash).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String presented = request.getHeader(HEADER);
        if (presented != null) {
            String clientId = clientFor(sha256(presented));
            if (clientId != null) {
                SecurityContext context = contexts.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        clientId, null, AuthorityUtils.createAuthorityList("ROLE_SCREENING_CLIENT")));
                contexts.setContext(context);
            }
        }
        chain.doFilter(request, response);
    }

    /** Compares against every key, without stopping at a match, so timing reveals nothing. */
    private String clientFor(byte[] presentedHash) {
        String clientId = null;
        for (int i = 0; i < hashes.size(); i++) {
            if (MessageDigest.isEqual(hashes.get(i), presentedHash)) {
                clientId = keys.get(i).clientId();
            }
        }
        return clientId;
    }

    private static byte[] sha256(String key) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
