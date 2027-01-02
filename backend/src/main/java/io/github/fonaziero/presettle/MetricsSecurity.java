package io.github.fonaziero.presettle;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class MetricsSecurity {

    @Bean
    @Order(3)
    SecurityFilterChain metricsFilterChain(
            HttpSecurity http,
            @Value("${presettle.metrics.password:}") String encodedPassword)
            throws Exception {

        var users = new InMemoryUserDetailsManager();

        if (!encodedPassword.isBlank()) {
            users.createUser(User.withUsername("prometheus")
                    .password(encodedPassword)
                    .roles("METRICS")
                    .build());
        }

        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(
                PasswordEncoderFactories.createDelegatingPasswordEncoder());

        return http
                .securityMatcher("/actuator/prometheus")
                .authenticationManager(new ProviderManager(provider))
                .authorizeHttpRequests(requests -> requests
                        .anyRequest().hasRole("METRICS"))
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(sessions -> sessions
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .build();
    }
}
