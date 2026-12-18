package com.wtn.gateway;

import com.nimbusds.jose.jwk.RSAKey;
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
import java.net.ConnectException;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Configuration
class SecurityConfig {
    @Bean
    ReactiveJwtDecoder decoder(@Value("${auth.certificate}") String path) throws Exception {
        RSAPublicKey key;
        try (var input = Files.newInputStream(Path.of(path))) {
            var certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
            certificate.checkValidity();
            key = (RSAPublicKey) certificate.getPublicKey();
        }
        String kid = new RSAKey.Builder(key).build().computeThumbprint().toString();
        var decoder = NimbusReactiveJwtDecoder.withPublicKey(key).signatureAlgorithm(SignatureAlgorithm.RS256).build();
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
    SecurityWebFilterChain security(ServerHttpSecurity http,
            @Value("${gateway.allowed-origins}") List<String> origins) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "If-Match", "Idempotency-Key"));
        cors.setExposedHeaders(List.of("Location", "Retry-After", "ETag"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);

        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);

        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
            .cors(c -> c.configurationSource(source))
            .authorizeExchange(auth -> auth
                .pathMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/users/*").hasAnyRole("CUSTOMER", "ADMIN")
                .pathMatchers(HttpMethod.PUT, "/api/users/*").hasAnyRole("CUSTOMER", "ADMIN")
                .pathMatchers(HttpMethod.GET, "/api/vehicles", "/api/vehicles/*").hasAnyRole("CUSTOMER", "STAFF", "ADMIN")
                .pathMatchers(HttpMethod.POST, "/api/vehicles").hasRole("ADMIN")
                .pathMatchers(HttpMethod.PUT, "/api/vehicles/*/status").hasAnyRole("STAFF", "ADMIN")
                .pathMatchers(HttpMethod.PUT, "/api/vehicles/*").hasRole("ADMIN")
                .pathMatchers(HttpMethod.DELETE, "/api/vehicles/*").hasRole("ADMIN")
                .pathMatchers(HttpMethod.GET, "/api/notifications").authenticated()
                .pathMatchers(HttpMethod.PUT, "/api/notifications/{id:[0-9]+}/read").authenticated()
                .pathMatchers(HttpMethod.POST, "/api/payments").hasRole("CUSTOMER")
                .pathMatchers(HttpMethod.GET, "/api/payments/{id:[0-9]+}", "/api/payments/{id:[0-9]+}/invoice")
                    .hasAnyRole("CUSTOMER", "ADMIN")
                .pathMatchers(HttpMethod.POST, "/api/bookings", "/api/bookings/quote",
                    "/api/bookings/{id:[0-9]+}/feedback").hasRole("CUSTOMER")
                .pathMatchers(HttpMethod.GET, "/api/bookings/reports/summary").hasRole("ADMIN")
                .pathMatchers(HttpMethod.GET, "/api/bookings").hasAnyRole("STAFF", "ADMIN")
                .pathMatchers(HttpMethod.GET, "/api/bookings/customer/*").hasAnyRole("CUSTOMER", "ADMIN")
                .pathMatchers(HttpMethod.GET, "/api/bookings/{id:[0-9]+}").hasAnyRole("CUSTOMER", "STAFF", "ADMIN")
                .pathMatchers(HttpMethod.PUT, "/api/bookings/{id:[0-9]+}/pickup", "/api/bookings/{id:[0-9]+}/return")
                    .hasAnyRole("STAFF", "ADMIN")
                .pathMatchers(HttpMethod.PUT, "/api/bookings/*/cancel").hasAnyRole("CUSTOMER", "ADMIN")
                .anyExchange().denyAll())
            .oauth2ResourceServer(resource -> resource.jwt(jwt ->
                jwt.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(converter))))
            .build();
    }

    // A recently stopped instance can remain in the discovery cache.
    @Bean
    @Order(-2)
    WebExceptionHandler unavailableInstance() {
        return (exchange, error) -> {
            if (error instanceof ConnectException && !exchange.getResponse().isCommitted()) {
                exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
                return exchange.getResponse().setComplete();
            }
            return Mono.error(error);
        };
    }
}
