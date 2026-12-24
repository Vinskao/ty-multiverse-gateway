package tw.com.tymgateway.config;

import java.util.Collection;
import java.util.Map;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.authorization.AuthorizationContext;

import reactor.core.publisher.Mono;

/**
 * 管理端點（監控、API 文件）只允許 Keycloak 角色 manage-users：realm_access.roles 或任一 resource_access.*.roles。
 * 匿名由 resource server 回 401，已登入但無此角色回 403。
 */
public final class KeycloakAdminAuthorization {

    static final String ADMIN_ROLE = "manage-users";

    private KeycloakAdminAuthorization() {
    }

    static Mono<AuthorizationDecision> check(Mono<Authentication> authentication, AuthorizationContext context) {
        return authentication
                .filter(Authentication::isAuthenticated)
                .map(auth -> new AuthorizationDecision(isAdmin(auth)))
                .defaultIfEmpty(new AuthorizationDecision(false));
    }

    public static boolean isAdmin(Authentication auth) {
        if (!(auth instanceof JwtAuthenticationToken jwtAuth)) {
            return false;
        }
        Map<String, Object> claims = jwtAuth.getToken().getClaims();
        if (hasRole(claims.get("realm_access"))) {
            return true;
        }
        if (claims.get("resource_access") instanceof Map<?, ?> clients) {
            for (Object client : clients.values()) {
                if (hasRole(client)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasRole(Object access) {
        return access instanceof Map<?, ?> map
                && map.get("roles") instanceof Collection<?> roles
                && roles.contains(ADMIN_ROLE);
    }
}
