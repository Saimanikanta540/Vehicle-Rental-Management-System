package com.wtn.auth.service;

import com.wtn.auth.entity.Account;
import com.wtn.auth.repository.AccountRepository;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class ProfileProvisioning {
    private static final Logger log = LoggerFactory.getLogger(ProfileProvisioning.class);
    private final AccountRepository accounts;
    private final RestClient users;

    public ProfileProvisioning(AccountRepository accounts, @Value("${services.user-url}") String url,
                               @Value("${services.internal-key}") String key) {
        this.accounts = accounts;
        var factory = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        users = RestClient.builder().baseUrl(url).requestFactory(factory)
            .defaultHeader("X-Profile-Key", key).build();
    }

    private record Profile(String name, String phone) {}

    public String ensureCreated(Account account) {
        if ("CREATED".equals(account.getProfileStatus())) return "CREATED";
        long id = account.getUserId();
        try {
            var response = users.put().uri("/internal/profiles/{id}", id)
                .body(new Profile(account.getPendingName(), account.getPendingPhone()))
                .retrieve().toBodilessEntity();
            if (response.getStatusCode().value() == 204) {
                accounts.markProfileCreated(id);
                return "CREATED";
            }
        } catch (RestClientException | DataAccessException | TransactionException ex) {
            // A timeout can also mean the profile committed and its acknowledgement was lost.
            log.warn("Profile {} remains pending ({})", id, ex.getClass().getSimpleName());
        }
        return "PENDING";
    }

    @Scheduled(initialDelay = 15000, fixedDelay = 60000)
    public void retryPending() {
        for (Account account : accounts.findByProfileStatusOrderByUserId("PENDING")) {
            ensureCreated(account);
        }
    }
}
