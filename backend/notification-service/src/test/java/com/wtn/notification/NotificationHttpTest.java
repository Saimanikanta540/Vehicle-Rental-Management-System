package com.wtn.notification;

import com.wtn.notification.entity.Notification;
import com.wtn.notification.repository.NotificationRepository;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.kafka.listener.auto-startup=false", "eureka.client.enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class NotificationHttpTest {
    @LocalServerPort int port;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean NotificationRepository notifications;
    @MockitoBean PlatformTransactionManager transactions;
    final HttpClient client = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach void setup() {
        for (String role : List.of("CUSTOMER","STAFF","ADMIN")) {
            when(decoder.decode(role)).thenReturn(Jwt.withTokenValue(role).header("alg","RS256").subject("7")
                .claim("role",role).build());
        }
        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid token"));
    }

    HttpResponse<String> send(String method, String suffix, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/notifications" + suffix))
            .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) request.header("Authorization","Bearer " + token);
        return client.send(request.build(),HttpResponse.BodyHandlers.ofString());
    }

    @Test void requiresBearer() throws Exception {
        assertEquals(401,send("GET","",null).statusCode());
        assertEquals(401,send("GET","","bad").statusCode());
        assertEquals(401,send("PUT","/1/read",null).statusCode());
        verifyNoInteractions(notifications);
    }

    @Test void allRolesHaveOnlyTheirOwnInbox() throws Exception {
        var page = PageRequest.of(0,20);
        when(notifications.inbox(7L,null,page)).thenReturn(Page.empty(page));
        for (String role : List.of("CUSTOMER","STAFF","ADMIN")) {
            var response = send("GET","?userId=8",role);
            assertEquals(200,response.statusCode());
            assertEquals(json.readTree("{\"items\":[],\"page\":0,\"size\":20,\"total\":0}"),
                json.readTree(response.body()));
            assertEquals(404,send("PUT","/77/read",role).statusCode());
        }
        verify(notifications,times(3)).markRead(77L,7L);
        verify(notifications,times(3)).findByNotificationIdAndUserId(77L,7L);
    }

    @Test void filtersAndReadsWithoutExposingInternalFields() throws Exception {
        var n = new Notification();
        ReflectionTestUtils.setField(n,"notificationId",4L);
        ReflectionTestUtils.setField(n,"bookingId",3L);
        ReflectionTestUtils.setField(n,"createdAt",LocalDateTime.of(2026,12,17,10,30));
        var page = PageRequest.of(1,2);
        when(notifications.inbox(7L,true,page)).thenReturn(new PageImpl<>(List.of(n),page,3));
        var response = send("GET","?page=1&size=2&unread=true","CUSTOMER");
        assertEquals(200,response.statusCode());
        var item = json.readTree(response.body()).path("items").get(0);
        assertEquals("4",item.path("notificationId").stringValue());
        assertEquals("2026-12-17T10:30:00Z",item.path("createdAt").stringValue());
        assertFalse(item.has("userId") || item.has("eventId"));
        ReflectionTestUtils.setField(n,"readAt",LocalDateTime.of(2026,12,17,11,0));
        when(notifications.findByNotificationIdAndUserId(4L,7L)).thenReturn(Optional.of(n));
        var result = send("PUT","/4/read","CUSTOMER");
        assertEquals(200,result.statusCode());
        assertEquals("2026-12-17T11:00:00Z",json.readTree(result.body()).path("readAt").stringValue());
    }

    @Test void rejectsInvalidParametersAndUnapprovedOperations() throws Exception {
        for (String query : List.of("?page=-1","?size=0","?size=101","?unread=invalid")) {
            assertEquals(400,send("GET",query,"CUSTOMER").statusCode());
        }
        assertEquals(400,send("PUT","/0/read","CUSTOMER").statusCode());
        assertEquals(403,send("POST","","ADMIN").statusCode());
        assertEquals(403,send("DELETE","/1","ADMIN").statusCode());
    }
}
