package com.wtn.auth;

import org.awaitility.Awaitility;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.env.Environment;
import java.time.Duration;

import com.wtn.auth.entity.*;
import com.wtn.auth.repository.AccountRepository;
import com.sun.net.httpserver.HttpServer;
import com.wtn.auth.service.ProfileProvisioning;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "eureka.client.enabled=${test.eureka:false}",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class AuthHttpTest {
    @Test
    void registrationSettings(@Autowired Environment env, @Autowired DiscoveryClient discovery,
                              @LocalServerPort int localPort) {
        String name = "auth-service";
        assertEquals(name, env.getProperty("spring.application.name"));
        assertEquals("127.0.0.1", env.getProperty("eureka.instance.hostname"));
        // The optional live check targets only a separate test registry.
        if (env.getProperty("eureka.client.enabled", Boolean.class, false)) {
            Awaitility.await().atMost(Duration.ofSeconds(60)).until(() ->
                discovery.getInstances(name).stream().anyMatch(instance ->
                    instance.getPort() == localPort && instance.getHost().equals("127.0.0.1")));
        }
    }

    @TempDir static Path directory;
    private static HttpServer users;
    private static volatile int userStatus;
    private static volatile String received;
    private static final String internalKey = UUID.randomUUID().toString();
    @Autowired ProfileProvisioning profiles;
    @Autowired SimpleDiscoveryProperties discovery;
    @Value("${auth.keystore-password}") char[] keystorePassword;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws Exception {
        // Use the actual JDK keytool format with a disposable key outside the repository.
        String tool = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        Path store = directory.resolve("auth.p12");
        String pass = UUID.randomUUID().toString();
        var command = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", tool).toString(),
            "-genkeypair", "-alias", "auth", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12",
            "-keystore", store.toString(), "-storepass:env", "TEST_KEY_PASSWORD", "-dname", "CN=AuthService");
        command.environment().put("TEST_KEY_PASSWORD", pass);
        assertEquals(0, command.start().waitFor());
        registry.add("auth.keystore", store::toString);
        registry.add("auth.keystore-password", () -> pass);
        users = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        users.createContext("/internal/profiles/7", exchange -> {
            try (exchange) {
                received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                boolean authorized = internalKey.equals(exchange.getRequestHeaders().getFirst("X-Profile-Key"));
                exchange.sendResponseHeaders(authorized && exchange.getRequestMethod().equals("PUT") ? userStatus : 403, -1);
            }
        });
        users.start();
        registry.add("services.internal-key", () -> internalKey);
        registry.add("spring.cloud.discovery.client.simple.instances.user-service[0].uri",
            () -> "http://127.0.0.1:" + users.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        if (users != null) users.stop(0);
    }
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

    private Account savedAccount() {
        Account saved = mock(Account.class);
        when(saved.getUserId()).thenReturn(7L);
        when(saved.getProfileStatus()).thenReturn("PENDING");
        when(saved.getPendingName()).thenReturn("Ravi Kumar");
        when(saved.getPendingPhone()).thenReturn("9876543210");
        when(accounts.saveAndFlush(any())).thenReturn(saved);
        return saved;
    }

    @Test
    void registersOnlyCustomerAndNeverReturnsPassword() throws Exception {
        userStatus = 503;
        savedAccount();
        var response = post("register", registration, UUID.randomUUID().toString(), null);
        assertEquals(201, response.statusCode(), response.body());
        assertEquals("/api/auth/accounts/7", response.headers().firstValue("Location").orElseThrow());
        assertEquals("PENDING", json.readTree(response.body()).get("profileStatus").asString());
        verify(accounts, never()).markProfileCreated(anyLong());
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
    void registrationCreatesProfileSynchronouslyWithoutCredentials() throws Exception {
        userStatus = 204;
        savedAccount();
        var response = post("register", registration, UUID.randomUUID().toString(), null);
        assertEquals(201, response.statusCode());
        assertEquals("CREATED", json.readTree(response.body()).get("profileStatus").asString());
        assertEquals(json.readTree("{\"name\":\"Ravi Kumar\",\"phone\":\"9876543210\"}"), json.readTree(received));
        var order = inOrder(accounts);
        order.verify(accounts).saveAndFlush(any());
        order.verify(accounts).markProfileCreated(7L);
    }

    @Test
    void missingUserInstanceKeepsRegistrationPendingUntilDiscoveryRecovers() throws Exception {
        Account saved = savedAccount();
        var instances = discovery.getInstances();
        var userInstances = instances.remove("user-service");
        assertNotNull(userInstances);
        userStatus = 204;
        try {
            var response = post("register", registration, UUID.randomUUID().toString(), null);
            assertEquals(201, response.statusCode(), response.body());
            assertEquals("PENDING", json.readTree(response.body()).get("profileStatus").asString());
            verify(accounts, never()).markProfileCreated(anyLong());
        } finally {
            instances.put("user-service", userInstances);
        }
        when(accounts.findByProfileStatusOrderByUserId("PENDING")).thenReturn(List.of(saved));
        profiles.retryPending();
        verify(accounts).markProfileCreated(7L);
    }

    @Test
    void retriesExistingPendingAccountsOnlyAfterAcknowledgement() {
        Account saved = savedAccount();
        when(accounts.findByProfileStatusOrderByUserId("PENDING")).thenReturn(List.of(saved));
        userStatus = 503;
        profiles.retryPending();
        verify(accounts, never()).markProfileCreated(anyLong());
        userStatus = 204;
        profiles.retryPending();
        verify(accounts).markProfileCreated(7L);
    }

    @Test
    void accountAccessRequiresServiceKey() throws Exception {
        Account account = savedAccount();
        when(account.isEnabled()).thenReturn(true);
        when(account.getRole()).thenReturn(Role.CUSTOMER);
        when(accounts.findById(7L)).thenReturn(Optional.of(account));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/internal/accounts/7/access"));
        assertEquals(401, client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode());
        var response = client.send(request.header("X-Profile-Key", internalKey).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertEquals("PENDING", json.readTree(response.body()).get("profileStatus").asString());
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
        verify(accounts, never()).saveAndFlush(any());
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
        // Reload the same PKCS12 as a second AuthService startup would.
        var config = new SecurityConfig();
        var reloaded = config.signingKey(directory.resolve("auth.p12").toString(), keystorePassword);
        Jwt verified = config.decoder(reloaded, accounts).decode(token);
        assertEquals("12", verified.getSubject());
        assertEquals(200, post("login", body, null, token).statusCode());
        verify(accounts, times(2)).findById(12L);
        assertEquals(401, post("login", body, null, "invalid").statusCode());
        assertEquals(401, post("login", body.replace(password, UUID.randomUUID().toString()), null, null).statusCode());
    }
}
