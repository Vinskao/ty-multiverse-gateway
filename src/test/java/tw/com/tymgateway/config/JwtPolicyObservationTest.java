package tw.com.tymgateway.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.filter.reactive.ServerWebExchangeContextFilter;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import static org.assertj.core.api.Assertions.assertThat;

class JwtPolicyObservationTest {
    private final List<JwtPolicyObservation.Event> events = new ArrayList<>();
    private final JwtPolicyObservation observer =
            new JwtPolicyObservation("https://issuer.example/realm", "site-api", events::add);

    @Test
    void matchingTokenEmitsNothingAndReturnsTheSameJwt() {
        Jwt jwt = token("https://issuer.example/realm", "site-api", "site-api", "site-web");
        assertThat(observer.observe(jwt, "GET /x")).isSameAs(jwt);
        assertThat(events).isEmpty();
    }

    @Test
    void mismatchesAreOnlyRecordedUsingFixedReasonCodes() {
        Jwt jwt = token("https://other.example/realm", "other-api", "unrelated-client", "mcp-client");
        assertThat(observer.observe(jwt, "PUT /maya-sawa/market/dashboard/analysis/:id")).isSameAs(jwt);
        assertThat(events).extracting(JwtPolicyObservation.Event::reason)
                .containsExactly("issuer_mismatch", "audience_mismatch", "admin_role_source_mismatch");
    }

    @Test
    void everyEventNamesTheClientAndTheRouteSoTheDifferenceCanBeTraced() {
        observer.observe(token("https://issuer.example/realm", "other-api", "site-api", "mcp-client"), "GET /palais/requests");
        assertThat(events).containsExactly(new JwtPolicyObservation.Event("audience_mismatch", "mcp-client", "GET /palais/requests"));
    }

    @Test
    void aClientIdWithUnsafeCharactersIsNeverWrittenToTheLog() {
        observer.observe(token("https://issuer.example/realm", "other-api", "site-api", "bad\nclient forged=1"), "GET /x");
        assertThat(events.get(0).azp()).isEqualTo("invalid");
        observer.observe(Jwt.withTokenValue("t").header("alg", "RS256").issuer("https://issuer.example/realm").audience(List.of("other-api")).build(), "GET /x");
        assertThat(events.get(1).azp()).isEqualTo("none");
    }

    @Test
    void routesDropQueriesAndAnythingThatLooksLikeAnIdentifier() {
        assertThat(JwtPolicyObservation.route("get", "/maya-sawa/market/dashboard/analysis/2330")).isEqualTo("GET /maya-sawa/market/dashboard/analysis/:id");
        assertThat(JwtPolicyObservation.route("GET", "/users/tianyi@example.com/profile")).isEqualTo("GET /users/:id/profile");
        assertThat(JwtPolicyObservation.route("GET", "/files/3f2a9c1e-7b1d-4c55-9a53-0d3f5d8f8a11")).isEqualTo("GET /files/:id");
        assertThat(JwtPolicyObservation.route("POST", "/palais/requests?token=secret")).isEqualTo("POST /palais/requests");
        assertThat(JwtPolicyObservation.route("GET", "/a/" + "x".repeat(200))).isEqualTo("GET /a/:id");
        assertThat(JwtPolicyObservation.route(null, null)).isEqualTo("unknown");
    }

    @Test
    void theExchangeFilterMakesTheRouteReadableWhereTheJwtDecoderRuns() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/palais/requests/42?token=secret").build());
        AtomicReference<String> route = new AtomicReference<>();
        new ServerWebExchangeContextFilter().filter(exchange, ex -> Mono.deferContextual(context -> {
            route.set(context.<ServerWebExchange>getOrEmpty(ServerWebExchangeContextFilter.EXCHANGE_CONTEXT_ATTRIBUTE)
                    .map(e -> JwtPolicyObservation.route(e.getRequest().getMethod().name(), e.getRequest().getPath().value()))
                    .orElse("unknown"));
            return Mono.empty();
        })).block();
        assertThat(route.get()).isEqualTo("GET /palais/requests/:id");
    }

    @Test
    void aTokenIssuedToTheExpectedClientPassesEvenWhenItsAudienceListsAnotherService() {
        observer.observe(token("https://issuer.example/realm", "account", "site-api", "site-api"), "GET /x");
        assertThat(events).isEmpty();
    }

    private Jwt token(String issuer, String audience, String roleClient, String azp) {
        return Jwt.withTokenValue("synthetic-token")
                .header("alg", "RS256")
                .issuer(issuer)
                .audience(List.of(audience))
                .claim("azp", azp)
                .claim("resource_access", Map.of(roleClient, Map.of("roles", List.of("manage-users"))))
                .build();
    }
}
