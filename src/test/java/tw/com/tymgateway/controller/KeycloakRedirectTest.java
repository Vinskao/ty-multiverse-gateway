package tw.com.tymgateway.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.web.reactive.function.client.ClientResponse.create;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

class KeycloakRedirectTest {

    @ParameterizedTest
    @CsvSource({
        "BAD_REQUEST, invalid_grant, BAD_REQUEST",
        "BAD_REQUEST, invalid_client, INTERNAL_SERVER_ERROR",
        "SERVICE_UNAVAILABLE, temporarily_unavailable, INTERNAL_SERVER_ERROR"
    })
    void mapsTokenExchangeFailures(HttpStatus upstreamStatus, String oauthError, HttpStatus expectedStatus) {
        KeycloakController controller = new KeycloakController();
        ReflectionTestUtils.setField(controller, "ssoUrl", "https://sso.example.test");
        ReflectionTestUtils.setField(controller, "realm", "PeopleSystem");
        ReflectionTestUtils.setField(controller, "clientId", "test-client");
        ReflectionTestUtils.setField(controller, "clientSecret", "test-secret");
        ReflectionTestUtils.setField(controller, "webClientBuilder", WebClient.builder()
                .exchangeFunction(request -> Mono.just(create(upstreamStatus)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"error\":\"" + oauthError + "\",\"error_description\":\"Upstream detail\"}")
                        .build())));

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("https://example.test/tymg/keycloak/redirect?code=invalid-code").build());
        controller.keycloakRedirect("invalid-code", exchange).block(java.time.Duration.ofSeconds(5));

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(expectedStatus);
        assertThat(exchange.getResponse().getCookies()).isEmpty();
        assertThat(exchange.getResponse().getHeaders().getLocation()).isNull();
        assertThat(exchange.getResponse().getBodyAsString().block()).isEmpty();
    }
}
