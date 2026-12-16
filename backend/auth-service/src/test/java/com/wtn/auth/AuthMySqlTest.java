package com.wtn.auth;

import com.wtn.auth.dto.AuthDtos.*;
import com.wtn.auth.entity.*;
import com.wtn.auth.repository.AccountRepository;
import com.wtn.auth.service.AuthService;
import com.wtn.auth.service.ProfileProvisioning;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "AUTH_TEST_DB", matches = "auth_db_test")
@SpringBootTest(properties = {"spring.datasource.url=jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/auth_db_test",
    "eureka.client.enabled=false", "services.internal-key=${random.uuid}"})
@Transactional
class AuthMySqlTest {
    @TestBean(methodName = "com.wtn.auth.AuthServiceTest#testKey") RSAKey signingKey;
    @MockitoBean ProfileProvisioning profiles;
    @Autowired AuthService auth;
    @Autowired AccountRepository accounts;
    @Autowired JwtDecoder decoder;
    @Autowired EntityManager entityManager;
    private final String email = UUID.randomUUID() + "@example.org";
    private final String password = UUID.randomUUID().toString();

    @Test
    void registerReplayAndLogin() {
        when(profiles.ensureCreated(any())).thenReturn("PENDING");
        var request = new Register("Demo", email, "1234567890", password);
        UUID key = UUID.randomUUID();
        Registration result = auth.register(request, key);
        assertEquals("PENDING", result.profileStatus());
        assertEquals(result, auth.register(request, key));
        Token token = auth.login(new Login(email, password));
        assertEquals(Role.CUSTOMER, token.role());
        assertEquals(result.userId(), decoder.decode(token.accessToken()).getSubject());
    }

    @Test
    void pendingAccountSurvivesAndAcknowledgementIsIdempotent() {
        when(profiles.ensureCreated(any())).thenReturn("PENDING");
        var result = auth.register(new Register("Demo", email, "1234567890", password), UUID.randomUUID());
        long id = Long.parseLong(result.userId());
        entityManager.clear();
        assertTrue(accounts.findByProfileStatusOrderByUserId("PENDING").stream()
            .anyMatch(row -> row.getUserId() == id));
        accounts.markProfileCreated(id);
        accounts.markProfileCreated(id);
        entityManager.clear();
        assertEquals("CREATED", accounts.findById(id).orElseThrow().getProfileStatus());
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
