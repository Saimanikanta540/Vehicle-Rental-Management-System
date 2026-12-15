package com.wtn.auth.service;

import com.wtn.auth.SecurityConfig;
import com.wtn.auth.dto.AuthDtos.*;
import com.wtn.auth.entity.Account;
import com.wtn.auth.repository.AccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final ProfileProvisioning profiles;
    private final String dummyHash;

    public AuthService(AccountRepository accounts, PasswordEncoder passwords, JwtEncoder encoder,
                       ProfileProvisioning profiles) {
        this.profiles = profiles;
        this.accounts = accounts;
        this.passwords = passwords;
        this.encoder = encoder;
        // Unknown emails still perform the same expensive password check.
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    // The repository commits the account before the HTTP call. Never hold a transaction across services.
    public Registration register(Register input, UUID key) {
        var replay = accounts.findByRegistrationKey(key.toString());
        if (replay.isPresent()) {
            Account account = replay.get();
            if (account.matchesRegistration(input.email(), input.name(), input.phone())
                    && passwords.matches(input.password(), account.getPasswordHash())) {
                return registration(account);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration key already used");
        }
        if (accounts.existsByEmail(input.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        var account = new Account(input.email(), passwords.encode(input.password()),
            key.toString(), input.name(), input.phone());
        return registration(accounts.saveAndFlush(account));
    }

    private Registration registration(Account account) {
        return new Registration(account.getUserId().toString(), profiles.ensureCreated(account));
    }

    public Access access(long id) {
        Account account = accounts.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        return new Access(account.isEnabled(), account.getRole(), account.getProfileStatus());
    }

    public Token login(Login input) {
        var account = accounts.findByEmail(input.email());
        String hash = account.map(Account::getPasswordHash).orElse(dummyHash);
        if (!passwords.matches(input.password(), hash) || account.isEmpty() || !account.get().isEnabled()) {
            log.warn("Login rejected");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        Account user = account.get();
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
            .issuer(SecurityConfig.ISSUER)
            .audience(List.of(SecurityConfig.AUDIENCE))
            .subject(user.getUserId().toString())
            .claim("role", user.getRole().name())
            .issuedAt(now).expiresAt(now.plus(SecurityConfig.LIFETIME))
            .id(UUID.randomUUID().toString()).build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Token(value, "Bearer", SecurityConfig.LIFETIME.toSeconds(),
            user.getUserId().toString(), user.getRole());
    }
}
