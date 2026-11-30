package tw.com.tymgateway.controller;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpCookie;
import org.springframework.http.ResponseCookie;
import org.springframework.http.server.reactive.ServerHttpRequest;

/**
 * Refresh token 只存在 HttpOnly cookie，前端 JavaScript 讀不到（2026-11-30 安全修復）。
 * Path 限 /tymg/keycloak，只有 introspect／logout 會帶上；SameSite=Strict 擋跨站請求。
 * 過渡期仍接受舊前端以表單送來的 refreshToken，但 cookie 優先，且回給瀏覽器的 body 一律移除 refresh_token。
 */
final class RefreshTokenCookie {

    static final String NAME = "tymg_rt";
    static final String PATH = "/tymg/keycloak";
    static final Duration DEFAULT_MAX_AGE = Duration.ofMinutes(30);

    private RefreshTokenCookie() {
    }

    static ResponseCookie issue(String refreshToken, Object refreshExpiresIn) {
        return base(refreshToken).maxAge(lifetime(refreshExpiresIn)).build();
    }

    static ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    static String resolve(ServerHttpRequest request, String legacyFormValue) {
        HttpCookie cookie = request.getCookies().getFirst(NAME);
        if (cookie != null && !cookie.getValue().isBlank()) {
            return cookie.getValue();
        }
        return legacyFormValue == null || legacyFormValue.isBlank() ? null : legacyFormValue;
    }

    static Map<String, Object> withoutRefreshToken(Map<String, Object> tokenBody) {
        Map<String, Object> copy = new LinkedHashMap<>(tokenBody);
        copy.remove("refresh_token");
        return copy;
    }

    private static ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value).httpOnly(true).secure(true).sameSite("Strict").path(PATH);
    }

    private static Duration lifetime(Object refreshExpiresIn) {
        long seconds;
        if (refreshExpiresIn instanceof Number n) {
            seconds = n.longValue();
        } else if (refreshExpiresIn instanceof String s) {
            try {
                seconds = Long.parseLong(s.trim());
            } catch (NumberFormatException e) {
                return DEFAULT_MAX_AGE;
            }
        } else {
            return DEFAULT_MAX_AGE;
        }
        return seconds > 0 ? Duration.ofSeconds(seconds) : DEFAULT_MAX_AGE;
    }
}
