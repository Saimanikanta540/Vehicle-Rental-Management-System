package com.wtn.auth;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.wtn.auth.repository.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    public static final String ISSUER = "auth-service";
    public static final String AUDIENCE = "vehicle-rental";
    public static final Duration LIFETIME = Duration.ofMinutes(15);

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    RSAKey signingKey(@Value("${auth.keystore}") String path,
                      @Value("${auth.keystore-password}") char[] password) throws Exception {
        KeyStore store = KeyStore.getInstance(Path.of(path).toFile(), password);
        RSAKey key = RSAKey.load(store, "auth", password);
        if (key == null || !key.isPrivate() || key.size() < 2048) {
            throw new IllegalStateException("Expected RSA private key under alias auth");
        }
        return new RSAKey.Builder(key).keyIDFromThumbprint().build();
    }

    @Bean
    JwtEncoder encoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    @Bean
    JwtDecoder decoder(RSAKey key, AccountRepository accounts) throws com.nimbusds.jose.JOSEException {
        var decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey())
            .signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(jwt -> {
            Instant now = Instant.now();
            var invalid = OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Invalid or expired access token", null));
            if (!ISSUER.equals(jwt.getClaimAsString("iss"))
                    || jwt.getAudience() == null || !jwt.getAudience().contains(AUDIENCE)
                    || jwt.getIssuedAt() == null || jwt.getIssuedAt().isAfter(now)
                    || (jwt.getNotBefore() != null && jwt.getNotBefore().isAfter(now))
                    || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(now)
                    || jwt.getExpiresAt().isAfter(jwt.getIssuedAt().plus(LIFETIME))
                    || jwt.getId() == null || !key.getKeyID().equals(jwt.getHeaders().get("kid"))) {
                return invalid;
            }
            long userId;
            try {
                userId = Long.parseLong(jwt.getSubject());
            } catch (NumberFormatException ex) {
                return invalid;
            }
            return accounts.findById(userId)
                .filter(account -> account.isEnabled() && account.getRole().name().equals(jwt.getClaimAsString("role")))
                .isPresent() ? OAuth2TokenValidatorResult.success() : invalid;
        });
        return decoder;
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
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/auth/register", "/api/auth/login"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/internal/accounts/*/access")
                .access((authentication, context) -> {
                    String supplied = context.getRequest().getHeader("X-Profile-Key");
                    return new AuthorizationDecision(supplied != null && MessageDigest.isEqual(
                        secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)));
                })
                .anyRequest().denyAll())
            .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
            .build();
    }
}
