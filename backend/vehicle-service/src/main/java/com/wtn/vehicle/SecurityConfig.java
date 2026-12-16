package com.wtn.vehicle;

import com.nimbusds.jose.jwk.RSAKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.security.authorization.AuthorizationDecision;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    @Profile("!local")
    JwtDecoder decoder(@Value("${auth.certificate}") String path) throws Exception {
        RSAPublicKey key;
        try (var input = Files.newInputStream(Path.of(path))) {
            var certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
            certificate.checkValidity();
            key = (RSAPublicKey) certificate.getPublicKey();
        }
        String kid = new RSAKey.Builder(key).build().computeThumbprint().toString();
        var decoder = NimbusJwtDecoder.withPublicKey(key).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(validator(kid));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> validator(String kid) {
        return jwt -> {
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
        };
    }

    private static boolean validUserId(String subject) {
        try {
            long id = Long.parseLong(subject);
            return id > 0 && Long.toString(id).equals(subject);
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, Environment env,
                                 @Value("${services.internal-key}") String secret) throws Exception {
        http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/vehicles", "/api/vehicles/**"));

        if (env.matchesProfiles("local")) {
            boolean isolated = java.util.Arrays.equals(env.getActiveProfiles(), new String[]{"local"})
                && "127.0.0.1".equals(env.getProperty("server.address"))
                && !env.getProperty("eureka.client.enabled", Boolean.class, true);
            return http.authorizeHttpRequests(auth -> {
                auth.requestMatchers("/actuator/health").permitAll();
                if (isolated) auth.requestMatchers("/api/vehicles", "/api/vehicles/**").permitAll();
                auth.anyRequest().denyAll();
            }).build();
        }

        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);

        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/internal/vehicles/*", "/internal/changes/*")
                .access((authentication, context) -> {
                    String supplied = context.getRequest().getHeader("X-Profile-Key");
                    return new AuthorizationDecision(!secret.isBlank() && secret.length() >= 32 && supplied != null
                        && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)));
                })
                .requestMatchers(HttpMethod.GET, "/api/vehicles", "/api/vehicles/*").hasAnyRole("CUSTOMER", "STAFF", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/vehicles").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/vehicles/*/status").hasAnyRole("STAFF", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/vehicles/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/vehicles/*").hasRole("ADMIN")
                .anyRequest().denyAll())
            .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
            .build();
    }
}
