package tw.com.tymgateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;

import tw.com.ty.common.security.config.BaseSecurityConfig;

/**
 * Gateway Security 配置
 *
 * <p>
 * 基于 AGENTS.md 的架构设计：
 * </p>
 * <ul>
 * <li>Gateway 负责统一认证入口（粗粒度）</li>
 * <li>验证所有请求的 JWT Token 有效性</li>
 * <li>路由级别的基础权限控制</li>
 * <li>不做具体方法级别的权限判断（由 Backend 负责）</li>
 * </ul>
 *
 * <p>
 * 参考文档：
 * </p>
 * <ul>
 * <li>ty-multiverse-gateway/AGENTS.md - Gateway 架构说明</li>
 * <li>ty-multiverse-frontend/AGENTS.md - API 路由定义</li>
 * </ul>
 *
 * @author TY Backend Team
 * @version 1.0
 * @since 2025
 * @see BaseSecurityConfig
 */
@Configuration
@EnableWebFluxSecurity
@Import(BaseSecurityConfig.class)
public class SecurityConfig {

    @Value("${keycloak.auth-server-url}")
    private String keycloakAuthServerUrl;

    @Value("${keycloak.realm}")
    private String keycloakRealm;

    @Value("${JWT_POLICY_OBSERVE:false}")
    private boolean observeJwtPolicy;

    @Value("${JWT_POLICY_EXPECTED_AUDIENCE:}")
    private String observedJwtAudience;

    /**
     * 配置 Security Web Filter Chain
     *
     * <p>
     * Gateway 的职责（粗粒度）：
     * </p>
     * <ul>
     * <li>验证 JWT Token 有效性</li>
     * <li>确保所有业务请求都有有效 Token</li>
     * <li>公共路径无需 Token</li>
     * </ul>
     *
     * <p>
     * 具体的方法级别权限控制由 Backend 的 @PreAuthorize 实现
     * </p>
     */
    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        return http
                // CSRF 配置
                .csrf(csrf -> csrf.disable())

                // 授权规则：路由级别（粗粒度）
                .authorizeExchange(exchanges -> exchanges
                        // ========================================
                        // CORS 预检请求：OPTIONS 方法完全放行
                        // CORS 預檢請求：OPTIONS 方法完全放行
                        // ========================================
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // ========================================
                        // 公共路径：无需 Token
                        // ========================================
                        // 健康檢查和监控
                        .pathMatchers("/tymg/health/**").permitAll()
                        // 探針只需 health；metrics/prometheus/info 與 API 文件僅限 manage-users（2026-11-30 安全修復）
                        .pathMatchers("/tymg/actuator/health", "/tymg/actuator/health/**").permitAll()
                        .pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .pathMatchers("/health/**").permitAll() // 內部探針對應路徑
                        .pathMatchers("/tymg/actuator/**", "/actuator/**",
                                "/tymg/swagger-ui/**", "/tymg/swagger-ui.html", "/tymg/v3/api-docs/**",
                                "/tymg/webjars/**", "/tymg/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/webjars/**")
                        .access(KeycloakAdminAuthorization::check)

                        // Keycloak OAuth endpoints
                        .pathMatchers("/tymg/keycloak/**").permitAll()

                        // Auth endpoints - Forward to Backend
                        .pathMatchers("/tymg/auth/**").permitAll()

                        // Public learning uses backend validated guest identity; private learner/mentor APIs stay authenticated.
                        .pathMatchers("/tymg/learn/public/**").permitAll()

                        // ========================================
                        // 业务路径：GET 请求放行，其他方法需要有效 Token
                        // ========================================
                        // People：讀取公開（含以 POST 實作的查詢），寫入需 JWT（落到下方 anyExchange）
                        .pathMatchers(HttpMethod.GET, "/tymg/people/**").permitAll()
                        .pathMatchers(HttpMethod.POST,
                                "/tymg/people/get-all",
                                "/tymg/people/get-by-name",
                                "/tymg/people/batchDamageWithWeapon").permitAll()
                        // Weapons：讀取公開，寫入需 JWT
                        .pathMatchers(HttpMethod.GET, "/tymg/weapons", "/tymg/weapons/**").permitAll()
                        // Gallery：讀取公開（getAll/getById 為 POST 查詢），寫入需 JWT
                        .pathMatchers(HttpMethod.GET, "/tymg/gallery/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/tymg/gallery/getAll", "/tymg/gallery/getById").permitAll()
                        // CKEditor：讀取公開（前端以 POST get-content 讀取），save-content 需 JWT
                        .pathMatchers(HttpMethod.GET, "/tymg/ckeditor/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/tymg/ckeditor/get-content").permitAll()
                        // 其他 Async API - 需要 Token
                        .pathMatchers(HttpMethod.GET, "/tymg/api/business-processes.bpmn", "/tymg/api/palais-access.bpmn", "/tymg/api/gateway.bpmn").permitAll()
                        .pathMatchers("/tymg/api/**").authenticated()

                        // ========================================
                        // 默认规则：需要有效 Token（JWT 验证已启用）
                        // ========================================
                        .pathMatchers("/maya-sawa/**", "/maya-v2/**", "/voyeur/**", "/paprika/**").permitAll()
                        .pathMatchers("/tymb", "/tymb/**").permitAll() // Backend owns authorization.
                        .anyExchange().authenticated())

                // OAuth2 Resource Server：JWT Token 验证
                // Gateway 负责统一认证入口（粗粒度）
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenConverter(exchange -> {
                            String path = exchange.getRequest().getPath().value();
                            if (path.equals("/tymb") || path.startsWith("/tymb/")
                                    || path.equals("/maya-sawa") || path.startsWith("/maya-sawa/")
                                    || path.equals("/maya-v2") || path.startsWith("/maya-v2/")
                                    || path.equals("/voyeur") || path.startsWith("/voyeur/")
                                    || path.equals("/paprika") || path.startsWith("/paprika/")) {
                                return reactor.core.publisher.Mono.empty();
                            }
                            return new org.springframework.security.oauth2.server.resource.web.server.authentication.ServerBearerTokenAuthenticationConverter()
                                    .convert(exchange);
                        })
                        .jwt(jwt -> jwt
                                .jwtDecoder(reactiveJwtDecoder())))

                .build();
    }

    /**
     * Reactive JWT Decoder 配置
     * 从 Keycloak 获取公钥验证 JWT Token
     */
    @Bean
    public ReactiveJwtDecoder reactiveJwtDecoder() {
        String jwkSetUri = keycloakAuthServerUrl + "/realms/" + keycloakRealm + "/protocol/openid-connect/certs";
        ReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri).build();
        if (!observeJwtPolicy || observedJwtAudience.isBlank()) {
            return decoder;
        }
        var logger = org.slf4j.LoggerFactory.getLogger(JwtPolicyObservation.class);
        var observer = new JwtPolicyObservation(keycloakAuthServerUrl + "/realms/" + keycloakRealm, observedJwtAudience,
                event -> logger.info("jwt_policy_observation reason={} azp={} route={}", event.reason(), event.azp(), event.route()));
        // The decoder only sees the token; the exchange filter below puts the request into the Reactor context for the route.
        return token -> decoder.decode(token).flatMap(jwt -> reactor.core.publisher.Mono.deferContextual(context -> {
            String route = context.<org.springframework.web.server.ServerWebExchange>getOrEmpty(
                            org.springframework.web.filter.reactive.ServerWebExchangeContextFilter.EXCHANGE_CONTEXT_ATTRIBUTE)
                    .map(exchange -> JwtPolicyObservation.route(exchange.getRequest().getMethod().name(), exchange.getRequest().getPath().value()))
                    .orElse("unknown");
            return reactor.core.publisher.Mono.just(observer.observe(jwt, route));
        }));
    }

    /** Only while observing: lets the JWT decoder know which route the token is used on. */
    @Bean
    @org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "JWT_POLICY_OBSERVE", havingValue = "true")
    public org.springframework.web.server.WebFilter jwtObservationExchangeContext() {
        return new org.springframework.web.filter.reactive.ServerWebExchangeContextFilter();
    }
}
