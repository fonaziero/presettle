package io.github.fonaziero.presettle.review.internal;

import java.io.IOException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Security for the dashboard API (ADR 0006): analysts log in with a username and password and keep a
 * session cookie. CSRF uses the single-page-app pattern: the token travels in an {@code XSRF-TOKEN}
 * cookie and comes back in the {@code X-XSRF-TOKEN} header, which Angular's HttpClient does by itself.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AnalystProperties.class)
class DashboardSecurity {

    private static final Logger log = LoggerFactory.getLogger(DashboardSecurity.class);

    @Bean
    @Order(2)
    SecurityFilterChain dashboardFilterChain(HttpSecurity http) throws Exception {
        var unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        return http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/session").permitAll()
                        .anyRequest().authenticated())
                .formLogin(login -> login
                        .loginProcessingUrl("/api/login")
                        .successHandler((request, response, auth) -> response.setStatus(HttpStatus.NO_CONTENT.value()))
                        .failureHandler(new AuthenticationEntryPointFailureHandler(unauthorized)))
                .logout(logout -> logout
                        .logoutUrl("/api/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .csrf(csrf -> csrf.spa())
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized))
                .requestCache(cache -> cache.disable())
                .build();
    }

    @Bean
    UserDetailsService analysts(AnalystProperties properties) {
        if (properties.analysts().isEmpty()) {
            log.warn("No dashboard analysts configured (presettle.dashboard.analysts): nobody can log in.");
        }
        return new InMemoryUserDetailsManager(properties.analysts().stream()
                .map(analyst -> User.withUsername(analyst.username())
                        .password(analyst.password())
                        .roles("ANALYST")
                        .build())
                .toList());
    }

    /** Lets the dashboard learn who is logged in; also hands out the CSRF cookie before login. */
    @RestController
    @Hidden
    static class SessionController {

        @GetMapping("/api/session")
        Map<String, Object> session(Authentication authentication) {
            boolean loggedIn = authentication != null && authentication.isAuthenticated()
                    && !"anonymousUser".equals(authentication.getName());
            return loggedIn
                    ? Map.of("authenticated", true, "username", authentication.getName())
                    : Map.of("authenticated", false);
        }
    }

    /** Loads the deferred CSRF token on every request, so the cookie is always set for the SPA. */
    static final class CsrfCookieFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
            chain.doFilter(request, response);
        }
    }
}
