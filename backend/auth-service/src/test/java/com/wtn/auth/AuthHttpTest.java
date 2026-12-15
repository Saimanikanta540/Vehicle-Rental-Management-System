package com.wtn.auth;

import com.wtn.auth.entity.*;
import com.wtn.auth.repository.AccountRepository;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
class AuthHttpTest {
    @MockitoBean AccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    @Autowired JsonMapper json;
    @LocalServerPort int port;

    private final HttpClient client = HttpClient.newHttpClient();
    private final String password = UUID.randomUUID().toString();
    private final String registration = """
        {"name":"Ravi Kumar","email":" Ravi@Example.org ","phone":"9876543210","password":"%s"}
        """.formatted(password).strip();

    private HttpResponse<String> post(String path, String body, String key, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/" + path))
            .header("Content-Type", "application/json");
        if (key != null) builder.header("Idempotency-Key", key);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void registersOnlyCustomerAndNeverReturnsPassword() throws Exception {
        Account saved = mock(Account.class);
        when(saved.getUserId()).thenReturn(7L);
        when(accounts.saveAndFlush(any())).thenReturn(saved);
        var response = post("register", registration, UUID.randomUUID().toString(), null);
        assertEquals(201, response.statusCode(), response.body());
        assertEquals("/api/auth/accounts/7", response.headers().firstValue("Location").orElseThrow());
        assertEquals("PENDING", json.readTree(response.body()).get("profileStatus").asString());
        var argument = ArgumentCaptor.forClass(Account.class);
        verify(accounts).saveAndFlush(argument.capture());
        Account account = argument.getValue();
        assertEquals(Role.CUSTOMER, account.getRole());
        assertTrue(account.matchesRegistration("ravi@example.org", "Ravi Kumar", "9876543210"));
        assertTrue(passwords.matches(password, account.getPasswordHash()));
        assertFalse(response.body().contains(password));
        assertFalse(response.body().contains(account.getPasswordHash()));
    }

    @Test
    void rejectsInvalidFieldsAndPrivilegeInjection() throws Exception {
        for (String bad : List.of(registration.replace("}", ",\"role\":\"ADMIN\"}"),
                registration.replace("9876543210", "abc"),
                registration.replace("Ravi@Example.org", "bad"),
                registration.replace(password, "short"),
                registration.replace(password, "é".repeat(37)))) {
            var response = post("register", bad, UUID.randomUUID().toString(), null);
            assertEquals(400, response.statusCode());
            assertTrue(json.readTree(response.body()).has("correlationId"));
            assertFalse(response.body().contains(password));
        }
        assertEquals(400, post("register", registration, null, null).statusCode());
        assertEquals(400, post("register", registration, "bad", null).statusCode());
        verifyNoInteractions(accounts);
    }

    @Test
    void loginAndBearerFilter() throws Exception {
        var user = mock(Account.class);
        when(user.getUserId()).thenReturn(12L);
        when(user.getPasswordHash()).thenReturn(passwords.encode(password));
        when(user.isEnabled()).thenReturn(true);
        when(user.getRole()).thenReturn(Role.STAFF);
        when(accounts.findByEmail("staff@example.org")).thenReturn(Optional.of(user));
        when(accounts.findById(12L)).thenReturn(Optional.of(user));
        String body = "{\"email\":\"STAFF@example.org\",\"password\":\"" + password + "\"}";
        var response = post("login", body, null, null);
        assertEquals(200, response.statusCode(), response.body());
        var result = json.readTree(response.body());
        assertEquals("Bearer", result.get("tokenType").asString());
        assertEquals("STAFF", result.get("role").asString());
        String token = result.get("accessToken").asString();
        assertEquals(200, post("login", body, null, token).statusCode());
        verify(accounts).findById(12L);
        assertEquals(401, post("login", body, null, "invalid").statusCode());
        assertEquals(401, post("login", body.replace(password, UUID.randomUUID().toString()), null, null).statusCode());
    }
}
