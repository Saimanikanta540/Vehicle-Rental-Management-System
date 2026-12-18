package com.wtn.booking;

import com.nimbusds.jose.jwk.RSAKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    RSAPublicKey verificationKey(@Value("${auth.certificate}") String path) throws Exception {
        try (var input = Files.newInputStream(Path.of(path))) {
            var certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
            certificate.checkValidity();
            return (RSAPublicKey) certificate.getPublicKey();
        }
    }

    @Bean
    JwtDecoder decoder(RSAPublicKey key) throws Exception {
        String kid = new RSAKey.Builder(key).build().computeThumbprint().toString();
        var decoder = NimbusJwtDecoder.withPublicKey(key).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(jwt -> {
            Instant now = Instant.now();
            String role = jwt.getClaimAsString("role");
            if (!"auth-service".equals(jwt.getClaimAsString("iss"))
                    || jwt.getAudience() == null || !jwt.getAudience().contains("vehicle-rental")
                    || !kid.equals(jwt.getHeaders().get("kid")) || jwt.getId() == null
                    || jwt.getIssuedAt() == null || jwt.getIssuedAt().isAfter(now)
                    || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(now)
                    || jwt.getExpiresAt().isAfter(jwt.getIssuedAt().plusSeconds(900))
                    || (jwt.getNotBefore() != null && jwt.getNotBefore().isAfter(now))
                    || !validUserId(jwt.getSubject())
                    || !("CUSTOMER".equals(role) || "ADMIN".equals(role) || "STAFF".equals(role))) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
            }
            return OAuth2TokenValidatorResult.success();
        });
        return decoder;
    }

    private boolean validUserId(String subject) {
        try {
            long id = Long.parseLong(subject);
            return id > 0 && Long.toString(id).equals(subject);
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, @Value("${services.internal-key}") String secret) throws Exception {
        if (secret.isBlank() || secret.length() < 32) throw new IllegalStateException("Set PROFILE_SERVICE_KEY");
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);

        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/bookings", "/api/bookings/**", "/internal/**"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers("/internal/**")
                .access((authentication, context) -> {
                    String supplied = context.getRequest().getHeader("X-Profile-Key");
                    return new AuthorizationDecision(supplied != null && MessageDigest.isEqual(
                        secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)));
                })
                .requestMatchers(HttpMethod.POST, "/api/bookings", "/api/bookings/quote",
                    "/api/bookings/{id:[0-9]+}/feedback").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/bookings/reports/summary").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings").hasAnyRole("STAFF", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings/customer/*").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings/{id:[0-9]+}").hasAnyRole("CUSTOMER", "STAFF", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/bookings/{id:[0-9]+}/pickup", "/api/bookings/{id:[0-9]+}/return")
                    .hasAnyRole("STAFF", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/bookings/*/cancel").hasAnyRole("CUSTOMER", "ADMIN")
                .anyRequest().denyAll())
            .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
            .build();
    }
}
