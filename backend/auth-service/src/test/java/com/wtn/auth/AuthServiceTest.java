package com.wtn.auth;

import com.wtn.auth.dto.AuthDtos.*;
import com.wtn.auth.controller.AuthController;
import jakarta.servlet.http.HttpServletRequest;
import com.wtn.auth.entity.*;
import com.wtn.auth.repository.AccountRepository;
import com.wtn.auth.service.AuthService;
import com.wtn.auth.service.ProfileProvisioning;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private static final SecurityConfig config = new SecurityConfig();
    private static final PasswordEncoder passwords = config.passwordEncoder();
    private static final String password = UUID.randomUUID().toString();
    private static final String hash = passwords.encode(password);
    private static JwtEncoder encoder;
    private static JwtDecoder decoder;
    private static AuthService service;
    private static final AccountRepository accounts = mock(AccountRepository.class);
    private static final String email = "customer@example.org";

    static RSAKey testKey() throws Exception {
        return new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
    }

    @BeforeAll
    static void setup() throws Exception {
        var key = testKey();
        encoder = config.encoder(key);
        decoder = config.decoder(key, accounts);
        service = new AuthService(accounts, passwords, encoder, mock(ProfileProvisioning.class));
    }

    @BeforeEach
    void resetAccounts() {
        reset(accounts);
    }

    private Account account(Role role, boolean enabled) {
        Account user = mock(Account.class);
        when(user.getUserId()).thenReturn(42L);
        when(user.getRole()).thenReturn(role);
        when(user.getPasswordHash()).thenReturn(hash);
        when(user.isEnabled()).thenReturn(enabled);
        when(accounts.findByEmail(email)).thenReturn(Optional.of(user));
        when(accounts.findById(42L)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void throttlesRepeatedLoginByEmail() {
        var controller = new AuthController(mock(AuthService.class));
        var request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        // Two full windows plus one attempt also covers a minute boundary during this test.
        for (int i = 0; i < 21; i++) {
            try {
                controller.login(new Login(email, password), request);
            } catch (ResponseStatusException ex) {
                assertEquals(429, ex.getStatusCode().value());
                return;
            }
        }
        fail("Expected the login limit to apply");
    }

    @Test
    void duplicateNormalizedEmailIsRejected() {
        when(accounts.existsByEmail(email)).thenReturn(true);
        var request = new Register("Customer", " CUSTOMER@Example.org ", "1234567890", password);
        var error = assertThrows(ResponseStatusException.class, () -> service.register(request, UUID.randomUUID()));
        assertEquals(409, error.getStatusCode().value());
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    void replayNeedsSameDetailsAndPassword() {
        UUID key = UUID.randomUUID();
        var existing = mock(Account.class);
        when(existing.getUserId()).thenReturn(1L);
        when(existing.matchesRegistration(email, "Customer", "1234567890")).thenReturn(true);
        when(existing.getPasswordHash()).thenReturn(hash);
        when(accounts.findByRegistrationKey(key.toString())).thenReturn(Optional.of(existing));
        var input = new Register("Customer", email, "1234567890", password);
        assertEquals("1", service.register(input, key).userId());
        var changed = new Register("Customer", email, "1234567890", UUID.randomUUID().toString());
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.register(changed, key)).getStatusCode().value());
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    void loginSignsAndValidatesAllRoles() {
        for (Role role : Role.values()) {
            account(role, true);
            Token token = service.login(new Login(email, password));
            Jwt jwt = decoder.decode(token.accessToken());
            assertEquals("42", jwt.getSubject());
            assertEquals(role.name(), jwt.getClaimAsString("role"));
            assertEquals("RS256", jwt.getHeaders().get("alg").toString());
            assertEquals(900, token.expiresIn());
            assertEquals(jwt.getIssuedAt().plusSeconds(900), jwt.getExpiresAt());
            assertNotNull(jwt.getId());
        }
    }

    @Test
    void disabledAndStaleRolesInvalidateIssuedTokens() {
        Account user = account(Role.ADMIN, true);
        String token = service.login(new Login(email, password)).accessToken();
        when(user.isEnabled()).thenReturn(false);
        assertThrows(JwtException.class, () -> decoder.decode(token));
        when(user.isEnabled()).thenReturn(true);
        when(user.getRole()).thenReturn(Role.STAFF);
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void invalidCredentialsHaveSameResponse() {
        Login attempt = new Login(email, password);
        var unknown = assertThrows(ResponseStatusException.class, () -> service.login(attempt));
        Account user = account(Role.CUSTOMER, false);
        var disabled = assertThrows(ResponseStatusException.class, () -> service.login(attempt));
        when(user.isEnabled()).thenReturn(true);
        var wrong = assertThrows(ResponseStatusException.class,
            () -> service.login(new Login(email, UUID.randomUUID().toString())));
        assertEquals(401, unknown.getStatusCode().value());
        assertEquals(unknown.getReason(), disabled.getReason());
        assertEquals(unknown.getReason(), wrong.getReason());
    }

    private String sign(JwtEncoder signer, String issuer, String audience, Instant expiry) {
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience))
            .subject("42").claim("role", "CUSTOMER").id(UUID.randomUUID().toString())
            .issuedAt(expiry.minusSeconds(900)).expiresAt(expiry).build();
        return signer.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
            .getTokenValue();
    }

    @Test
    void rejectsExpiredWrongIssuerAudienceAndSignature() throws Exception {
        account(Role.CUSTOMER, true);
        Instant future = Instant.now().plusSeconds(120);
        JwtEncoder other = config.encoder(testKey());
        for (String bad : List.of(
                sign(encoder, "auth-service", "vehicle-rental", Instant.now().minusSeconds(1)),
                sign(encoder, "other", "vehicle-rental", future),
                sign(encoder, "auth-service", "other", future),
                sign(other, "auth-service", "vehicle-rental", future))) {
            assertThrows(JwtException.class, () -> decoder.decode(bad));
        }
    }
}
