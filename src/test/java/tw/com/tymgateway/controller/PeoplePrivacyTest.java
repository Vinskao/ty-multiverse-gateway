package tw.com.tymgateway.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;
import tw.com.tymgateway.config.SecurityConfig;
import tw.com.tymgateway.dto.AsyncResultMessage;
import tw.com.tymgateway.service.AsyncResultRegistry;

/** Anybody may read the characters; only the email is kept for administrators. Invented data. */
@WebFluxTest(controllers = AsyncPeopleProxyController.class)
@ContextConfiguration(classes = { AsyncPeopleProxyController.class, SecurityConfig.class })
@Import(PeoplePrivacyTest.Backend.class)
@TestPropertySource(properties = { "keycloak.auth-server-url=http://localhost:1/auth", "keycloak.realm=test" })
class PeoplePrivacyTest {

    @TestConfiguration
    static class Backend {
        @Bean
        WebClient backendWebClient() {
            return WebClient.builder().exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.ACCEPTED)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body("{\"success\":true,\"code\":202,\"message\":\"ok\",\"requestId\":\"r1\"}").build())).build();
        }
    }

    private static final Map<String, Object> PERSON = Map.of("name", "Somebody", "email", "somebody@example.test", "dob", "2000-01-01",
            "pp", "invented", "heightCm", 170, "boobsSize", "C", "personality", "calm");

    @MockBean
    private AsyncResultRegistry results;
    @Autowired
    private WebTestClient client;

    private void answer(Object data) {
        AsyncResultMessage message = new AsyncResultMessage();
        message.setRequestId("r1");
        message.setStatus("completed");
        message.setData(data);
        when(results.awaitResult(any(), any())).thenReturn(Mono.just(message));
    }

    @BeforeEach
    void list() {
        answer(List.of(PERSON));
    }

    private WebTestClient.BodyContentSpec read(WebTestClient as, String path) {
        return as.post().uri(path).contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Somebody\"}").exchange().expectStatus().isOk().expectBody();
    }

    private WebTestClient member(String role) {
        return client.mutateWith(mockJwt().jwt(jwt -> jwt.claim("realm_access", Map.of("roles", List.of(role)))));
    }

    @Test
    void visitorsAndMembersGetEverythingButTheEmail() {
        for (WebTestClient viewer : List.of(client, member("user"))) {
            read(viewer, "/tymg/people/get-all").jsonPath("$[0].email").doesNotHaveJsonPath().jsonPath("$[0].pp").doesNotHaveJsonPath().jsonPath("$[0].dob").isEqualTo("2000-01-01")
                    .jsonPath("$[0].heightCm").isEqualTo(170).jsonPath("$[0].boobsSize").isEqualTo("C").jsonPath("$[0].personality").isEqualTo("calm");
        }
    }

    @Test
    void oneCharacterByNameFollowsTheSameRule() {
        answer(PERSON);
        read(client, "/tymg/people/get-by-name").jsonPath("$.name").isEqualTo("Somebody").jsonPath("$.email").doesNotHaveJsonPath();
    }

    @Test
    void administratorsGetTheWholeRecordSoSavingItLosesNothing() {
        read(member("manage-users"), "/tymg/people/get-all").jsonPath("$[0].email").isEqualTo("somebody@example.test").jsonPath("$[0].dob").isEqualTo("2000-01-01");
    }
}
