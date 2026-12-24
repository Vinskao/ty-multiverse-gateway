package tw.com.tymgateway.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;

import reactor.core.publisher.Mono;
import tw.com.tymgateway.config.KeycloakAdminAuthorization;

/**
 * Character records are public, their contact and identity data is not: only administrators (manage-users) get it.
 * The keys are left out instead of emptied, so the editing page can tell an incomplete record from an empty field.
 */
final class PeoplePrivacy {

    static final Set<String> CONFIDENTIAL = Set.of("email", "dob");

    private PeoplePrivacy() {
    }

    static Mono<ResponseEntity<Object>> forViewer(ResponseEntity<Object> response) {
        return ReactiveSecurityContextHolder.getContext()
                .map(context -> KeycloakAdminAuthorization.isAdmin(context.getAuthentication()))
                .defaultIfEmpty(false)
                .map(admin -> admin ? response
                        : ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders()).body(without(response.getBody())));
    }

    private static Object without(Object data) {
        if (data instanceof List<?> list) {
            return list.stream().map(PeoplePrivacy::without).toList();
        }
        if (data instanceof Map<?, ?> map) {
            Map<Object, Object> open = new LinkedHashMap<>();
            map.forEach((key, value) -> {
                if (!CONFIDENTIAL.contains(String.valueOf(key))) {
                    open.put(key, value);
                }
            });
            return open;
        }
        return data;
    }
}
