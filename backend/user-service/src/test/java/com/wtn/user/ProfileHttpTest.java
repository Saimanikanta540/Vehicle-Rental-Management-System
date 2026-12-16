package com.wtn.user;

import org.awaitility.Awaitility;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.env.Environment;
import java.time.Duration;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import com.wtn.user.entity.Profile;
import com.wtn.user.repository.ProfileRepository;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryProperties;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "eureka.client.enabled=${test.eureka:false}",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class ProfileHttpTest {
    @Test
    void registrationSettings(@Autowired Environment env, @Autowired DiscoveryClient discovery,
                              @LocalServerPort int localPort) {
        String name = "user-service";
        assertEquals(name, env.getProperty("spring.application.name"));
        assertEquals("127.0.0.1", env.getProperty("eureka.instance.hostname"));
        // The optional live check targets only a separate test registry.
        if (env.getProperty("eureka.client.enabled", Boolean.class, false)) {
            Awaitility.await().atMost(Duration.ofSeconds(60)).until(() ->
                discovery.getInstances(name).stream().anyMatch(instance ->
                    instance.getPort() == localPort && instance.getHost().equals("127.0.0.1")));
        }
    }

    private static final String key = UUID.randomUUID().toString();
    private static final String UPDATE = """
        {"name":"Ravi Kumar","phone":"1234567890","version":0}
        """.strip();
    private static HttpServer auth;
    private static RSAKey signer;
    private static volatile int authStatus;
    private static volatile String access;
    private final HttpClient client = HttpClient.newHttpClient();
    @MockitoBean ProfileRepository profiles;
    @Autowired SimpleDiscoveryProperties discovery;
    @TestBean RSAPublicKey verificationKey;
    @LocalServerPort int port;

    static RSAPublicKey verificationKey() throws Exception {
        signer = new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
        return signer.toRSAPublicKey();
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws Exception {
        auth = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        auth.createContext("/internal/accounts/", exchange -> {
            try (exchange) {
                boolean trusted = key.equals(exchange.getRequestHeaders().getFirst("X-Profile-Key"));
                byte[] body = access.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(trusted ? authStatus : 403, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        auth.start();
        registry.add("spring.cloud.discovery.client.simple.instances.auth-service[0].uri",
            () -> "http://127.0.0.1:" + auth.getAddress().getPort());
        registry.add("services.internal-key", () -> key);
    }

    @AfterAll
    static void stop() {
        if (auth != null) auth.stop(0);
    }

    @BeforeEach
    void setup() {
        authStatus = 200;
        access = "{\"enabled\":true,\"role\":\"CUSTOMER\",\"profileStatus\":\"CREATED\"}";
    }

    private String issue(RSAKey signingKey, String issuer, String audience, String role, int remaining) throws Exception {
        Instant expiry = Instant.now().plusSeconds(remaining);
        var claims = new JWTClaimsSet.Builder().issuer(issuer).audience(audience).subject("7")
            .claim("role", role).jwtID(UUID.randomUUID().toString())
            .issueTime(Date.from(expiry.minusSeconds(900))).expirationTime(Date.from(expiry)).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signer.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    private String token(String role) throws Exception {
        return issue(signer, "auth-service", "vehicle-rental", role, 800);
    }

    private HttpResponse<String> request(String path, String body, String token, String internal) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (body != null) request.header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (internal != null) request.header("X-Profile-Key", internal);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void customerReadsAndUpdatesOwnProfile() throws Exception {
        var profile = new Profile(7L, "Ravi", "1234567890");
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(profiles.saveAndFlush(profile)).thenReturn(profile);
        String jwt = token("CUSTOMER");
        var read = request("/api/users/7", null, jwt, null);
        assertEquals(200, read.statusCode(), read.body());
        assertTrue(read.body().contains("\"userId\":\"7\""));
        var edit = request("/api/users/7", UPDATE, jwt, null);
        assertEquals(200, edit.statusCode(), edit.body());
        assertEquals("Ravi Kumar", profile.getName());
        verify(profiles).saveAndFlush(profile);
    }

    @Test
    void adminCanManageAnotherProfile() throws Exception {
        access = access.replace("CUSTOMER", "ADMIN");
        Profile target = new Profile(8L, "Other", "1234567890");
        when(profiles.findById(8L)).thenReturn(Optional.of(target));
        when(profiles.saveAndFlush(target)).thenReturn(target);
        String jwt = token("ADMIN");
        assertEquals(200, request("/api/users/8", null, jwt, null).statusCode());
        assertEquals(200, request("/api/users/8", UPDATE, jwt, null).statusCode());
    }

    @Test
    void customersCannotReadOrEditAnotherUserAndStaffCannotManageProfiles() throws Exception {
        String jwt = token("CUSTOMER");
        assertEquals(403, request("/api/users/8", null, jwt, null).statusCode());
        assertEquals(403, request("/api/users/8", UPDATE, jwt, null).statusCode());
        assertEquals(403, request("/api/users/7", null, token("STAFF"), null).statusCode());
        verifyNoInteractions(profiles);
    }

    @Test
    void rejectsMissingMalformedExpiredAndUntrustedTokens() throws Exception {
        RSAKey other = new RSAKeyGenerator(2048).generate();
        for (String bad : Arrays.asList(null, "malformed", token("ROOT"),
                issue(signer, "auth-service", "vehicle-rental", "CUSTOMER", -1),
                issue(other, "auth-service", "vehicle-rental", "CUSTOMER", 60),
                issue(signer, "wrong", "vehicle-rental", "CUSTOMER", 60),
                issue(signer, "auth-service", "wrong", "CUSTOMER", 60))) {
            assertEquals(401, request("/api/users/7", null, bad, null).statusCode());
        }
        verifyNoInteractions(profiles);
    }

    @Test
    void rejectsRoleInjectionInvalidInputAndStaleVersion() throws Exception {
        String jwt = token("CUSTOMER");
        for (String invalid : List.of(UPDATE.replace("}", ",\"role\":\"ADMIN\"}"),
                UPDATE.replace("Ravi Kumar", " "), UPDATE.replace("1234567890", "invalid"))) {
            assertEquals(400, request("/api/users/7", invalid, jwt, null).statusCode());
        }
        when(profiles.findById(7L)).thenReturn(Optional.of(new Profile(7, "Ravi", "1234567890")));
        assertEquals(409, request("/api/users/7", UPDATE.replace(":0}", ":1}"), jwt, null).statusCode());
        verify(profiles, never()).saveAndFlush(any());
    }

    @Test
    void provisioningRequiresServiceCredentialAndAcknowledgesReplays() throws Exception {
        String path = "/internal/profiles/7";
        String body = "{\"name\":\"Ravi\",\"phone\":\"1234567890\"}";
        assertEquals(401, request(path, body, null, null).statusCode());
        assertEquals(403, request(path, body, token("ADMIN"), "bad").statusCode());
        verifyNoInteractions(profiles);
        assertEquals(204, request(path, body, null, key).statusCode());
        assertEquals(204, request(path, body, null, key).statusCode());
        verify(profiles, times(2)).createIfMissing(7, "Ravi", "1234567890");
    }

    @Test
    void pendingIsDistinctFromMissing() throws Exception {
        String jwt = token("CUSTOMER");
        assertEquals(404, request("/api/users/7", null, jwt, null).statusCode());
        access = access.replace("CREATED", "PENDING");
        var pending = request("/api/users/7", null, jwt, null);
        assertEquals(202, pending.statusCode());
        assertEquals("60", pending.headers().firstValue("Retry-After").orElseThrow());
    }

    @Test
    void missingAuthInstanceFailsClosed() throws Exception {
        var instances = discovery.getInstances();
        var authInstances = instances.remove("auth-service");
        assertNotNull(authInstances);
        try {
            assertEquals(503, request("/api/users/7", UPDATE, token("CUSTOMER"), null).statusCode());
            verifyNoInteractions(profiles);
        } finally {
            instances.put("auth-service", authInstances);
        }
    }

    @Test
    void rejectsDisabledAccountsChangedRolesAndAuthOutages() throws Exception {
        String jwt = token("CUSTOMER");
        access = access.replace("true", "false");
        assertEquals(401, request("/api/users/7", null, jwt, null).statusCode());
        access = access.replace("false", "true").replace("CUSTOMER", "ADMIN");
        assertEquals(401, request("/api/users/7", null, jwt, null).statusCode());
        authStatus = 503;
        assertEquals(503, request("/api/users/7", UPDATE, jwt, null).statusCode());
        verifyNoInteractions(profiles);
    }
}
