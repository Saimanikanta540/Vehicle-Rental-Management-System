package com.wtn.auth;

import com.wtn.auth.dto.AuthDtos.*;
import com.wtn.auth.entity.*;
import com.wtn.auth.repository.AccountRepository;
import com.wtn.auth.service.AuthService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "AUTH_TEST_DB", matches = "auth_db_test")
@SpringBootTest(properties = "spring.datasource.url=jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/auth_db_test")
@Transactional
class AuthMySqlTest {
    @Autowired AuthService auth;
    @Autowired AccountRepository accounts;
    @Autowired JwtDecoder decoder;
    private final String email = UUID.randomUUID() + "@example.org";
    private final String password = UUID.randomUUID().toString();

    @Test
    void registerReplayAndLogin() {
        var request = new Register("Demo", email, "1234567890", password);
        UUID key = UUID.randomUUID();
        Registration result = auth.register(request, key);
        assertEquals(result, auth.register(request, key));
        Token token = auth.login(new Login(email, password));
        assertEquals(Role.CUSTOMER, token.role());
        assertEquals(result.userId(), decoder.decode(token.accessToken()).getSubject());
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        auth.register(new Register("Demo", email, "1234567890", password), UUID.randomUUID());
        var original = accounts.findByEmail(email).orElseThrow();
        var duplicate = new Account(email, original.getPasswordHash(), UUID.randomUUID().toString(),
            "Another", "1234567890");
        assertThrows(DataIntegrityViolationException.class, () -> accounts.saveAndFlush(duplicate));
    }
}
