package tw.com.tymgateway.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

class RefreshTokenCookieTest {

    @Test
    void issue_Should_BeHttpOnlySecureStrictAndScopedToKeycloakPath() {
        ResponseCookie c = RefreshTokenCookie.issue("rt-1", 1800);
        assertThat(c.getName()).isEqualTo(RefreshTokenCookie.NAME);
        assertThat(c.getValue()).isEqualTo("rt-1");
        assertThat(c.isHttpOnly()).isTrue();
        assertThat(c.isSecure()).isTrue();
        assertThat(c.getSameSite()).isEqualTo("Strict");
        assertThat(c.getPath()).isEqualTo("/tymg/keycloak");
        assertThat(c.getMaxAge()).isEqualTo(Duration.ofSeconds(1800));
    }

    @Test
    void issue_Should_UseDefaultLifetime_When_ExpiryMissingOrInvalid() {
        assertThat(RefreshTokenCookie.issue("rt", null).getMaxAge()).isEqualTo(RefreshTokenCookie.DEFAULT_MAX_AGE);
        assertThat(RefreshTokenCookie.issue("rt", "abc").getMaxAge()).isEqualTo(RefreshTokenCookie.DEFAULT_MAX_AGE);
        assertThat(RefreshTokenCookie.issue("rt", "600").getMaxAge()).isEqualTo(Duration.ofSeconds(600));
        assertThat(RefreshTokenCookie.issue("rt", 0).getMaxAge()).isEqualTo(RefreshTokenCookie.DEFAULT_MAX_AGE);
    }

    @Test
    void clear_Should_ExpireCookieOnSamePath() {
        ResponseCookie c = RefreshTokenCookie.clear();
        assertThat(c.getMaxAge()).isEqualTo(Duration.ZERO);
        assertThat(c.getPath()).isEqualTo("/tymg/keycloak");
        assertThat(c.isHttpOnly()).isTrue();
    }

    @Test
    void resolve_Should_PreferCookieOverLegacyFormValue() {
        MockServerHttpRequest req = MockServerHttpRequest.post("/tymg/keycloak/introspect")
                .cookie(new org.springframework.http.HttpCookie(RefreshTokenCookie.NAME, "from-cookie")).build();
        assertThat(RefreshTokenCookie.resolve(req, "from-form")).isEqualTo("from-cookie");
    }

    @Test
    void resolve_Should_FallBackToLegacyFormValue_When_NoCookie() {
        MockServerHttpRequest req = MockServerHttpRequest.post("/tymg/keycloak/introspect").build();
        assertThat(RefreshTokenCookie.resolve(req, "from-form")).isEqualTo("from-form");
        assertThat(RefreshTokenCookie.resolve(req, " ")).isNull();
        assertThat(RefreshTokenCookie.resolve(req, null)).isNull();
    }

    @Test
    void withoutRefreshToken_Should_RemoveSecretFromBrowserBody() {
        Map<String, Object> body = new HashMap<>(Map.of("access_token", "at", "refresh_token", "rt", "expires_in", 300));
        Map<String, Object> out = RefreshTokenCookie.withoutRefreshToken(body);
        assertThat(out).containsKeys("access_token", "expires_in").doesNotContainKey("refresh_token");
    }
}
