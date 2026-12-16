package com.wtn.user.service;

import com.wtn.user.dto.ProfileDtos.*;
import com.wtn.user.repository.ProfileRepository;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerInterceptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileService {
    private final ProfileRepository profiles;
    private final RestClient auth;

    public ProfileService(ProfileRepository profiles, LoadBalancerInterceptor loadBalancer,
                          @Value("${services.internal-key}") String key) {
        this.profiles = profiles;
        var factory = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        // Only this business client uses discovery. Eureka contacts its registry directly.
        auth = RestClient.builder().baseUrl("http://auth-service").requestFactory(factory)
            .requestInterceptor(loadBalancer)
            .defaultHeader("X-Profile-Key", key).build();
    }

    public void provision(long id, Create request) {
        profiles.createIfMissing(id, request.name().strip(), request.phone());
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and authentication.name == #id.toString())")
    public Optional<View> get(long id, Jwt caller) {
        Access current = verifyCaller(caller);
        var profile = profiles.findById(id);
        if (profile.isPresent()) return profile.map(View::from);

        Access target = caller.getSubject().equals(Long.toString(id)) ? current : lookup(Long.toString(id));
        if (target != null && "PENDING".equals(target.profileStatus())) return Optional.empty();
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found");
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and authentication.name == #id.toString())")
    public View update(long id, Update request, Jwt caller) {
        verifyCaller(caller);
        var profile = profiles.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
        if (profile.getVersion() != request.version()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reload the latest profile before editing");
        }
        profile.edit(request.name().strip(), request.phone());
        return View.from(profiles.saveAndFlush(profile));
    }

    private record Access(boolean enabled, String role, String profileStatus) {}

    private Access verifyCaller(Jwt caller) {
        Access current = lookup(caller.getSubject());
        if (current == null || !current.enabled() || !caller.getClaimAsString("role").equals(current.role())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account access changed");
        }
        return current;
    }

    private Access lookup(String id) {
        try {
            return auth.get().uri("/internal/accounts/{id}/access", id).retrieve().body(Access.class);
        } catch (HttpClientErrorException.NotFound missing) {
            return null;
        } catch (IllegalStateException | RestClientException unavailable) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cannot verify account access");
        }
    }
}
