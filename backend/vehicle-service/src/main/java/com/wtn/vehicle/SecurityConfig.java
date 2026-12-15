package com.wtn.vehicle;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http, Environment env) throws Exception {
        boolean local = java.util.Arrays.equals(env.getActiveProfiles(), new String[]{"local"})
            && "127.0.0.1".equals(env.getProperty("server.address"));
        if (local) {
            http.csrf(csrf -> csrf.disable());
        }
        return http.authorizeHttpRequests(rules -> {
            rules.requestMatchers("/actuator/health").permitAll();
            if (local) {
                rules.requestMatchers("/api/vehicles", "/api/vehicles/**").permitAll();
            }
            rules.anyRequest().denyAll();
        }).build();
    }
}
