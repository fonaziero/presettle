package io.github.fonaziero.presettle.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Security for the screening API: API keys only, stateless, its own filter chain so the dashboard can
 * use a different authentication method (ADR 0009).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ApiKeyProperties.class)
@SecurityScheme(name = ScreeningApiSecurity.SCHEME, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.HEADER, paramName = ApiKeyAuthenticationFilter.HEADER)
class ScreeningApiSecurity {

    static final String SCHEME = "apiKey";

    private static final Logger log = LoggerFactory.getLogger(ScreeningApiSecurity.class);

    @Bean
    @Order(1)
    SecurityFilterChain screeningApiFilterChain(HttpSecurity http, ApiKeyProperties properties) throws Exception {
        if (properties.keys().isEmpty()) {
            log.warn("No screening API keys configured (presettle.screening-api.keys): "
                    + "POST /v1/screenings will refuse every call. See scripts/generate-api-key.sh.");
        }
        return http
                .securityMatcher("/v1/**")
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .addFilterBefore(new ApiKeyAuthenticationFilter(properties), BasicAuthenticationFilter.class)
                // Clients send a header, not a cookie, so there is no session and nothing for CSRF to protect.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized()))
                .build();
    }

    private static AuthenticationEntryPoint unauthorized() {
        return (request, response, e) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write("""
                    {"type":"about:blank","title":"Unauthorized","status":401,\
                    "detail":"Missing or unknown API key in the X-API-Key header"}""");
        };
    }
}
