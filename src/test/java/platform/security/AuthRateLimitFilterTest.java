package platform.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** Limite de débit des routes d'authentification (11.1) : 429 au-delà de la limite, par IP et par route. */
class AuthRateLimitFilterTest {

    private static final int LIMIT = 3;

    /** 10 h 00 min 15 s : au milieu d'une fenêtre d'une minute. */
    private final AtomicLong now = new AtomicLong(36_000_000L + 15_000L);
    private final AuthRateLimitFilter filter = new AuthRateLimitFilter(LIMIT, now::get);
    private final AtomicInteger passed = new AtomicInteger();
    private final FilterChain chain = (req, res) -> passed.incrementAndGet();

    private MockHttpServletResponse call(String method, String path, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, path);
        req.setServletPath(path);
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        return res;
    }

    private MockHttpServletResponse login(String ip) throws Exception {
        return call("POST", "/api/auth/login", ip);
    }

    @Test
    @DisplayName("Jusqu'à la limite : requêtes transmises ; au-delà : 429 avec Retry-After et message JSON")
    void blocksBeyondLimit() throws Exception {
        for (int i = 0; i < LIMIT; i++) assertThat(login("1.1.1.1").getStatus()).isEqualTo(200);
        MockHttpServletResponse blocked = login("1.1.1.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isEqualTo("45");
        assertThat(blocked.getContentType()).startsWith("application/json");
        assertThat(blocked.getContentAsString()).contains("\"status\":429", "Trop de tentatives");
        assertThat(passed).hasValue(LIMIT);
    }

    @Test
    @DisplayName("Compteurs séparés par adresse IP et par route")
    void separateCounters() throws Exception {
        for (int i = 0; i < LIMIT; i++) login("1.1.1.1");
        assertThat(login("1.1.1.1").getStatus()).isEqualTo(429);
        assertThat(login("2.2.2.2").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/auth/register", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("La minute suivante, le compteur repart de zéro")
    void resetsNextMinute() throws Exception {
        for (int i = 0; i <= LIMIT; i++) login("1.1.1.1");
        assertThat(login("1.1.1.1").getStatus()).isEqualTo(429);
        now.addAndGet(45_000L);                                  // 10 h 01 min 00 s
        assertThat(login("1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("Hors périmètre : requêtes GET et routes hors /api/auth/ jamais limitées")
    void outsideScope() throws Exception {
        for (int i = 0; i < LIMIT * 3; i++) {
            assertThat(call("GET", "/api/auth/me", "1.1.1.1").getStatus()).isEqualTo(200);
            assertThat(call("POST", "/api/jobs/1/applications", "1.1.1.1").getStatus()).isEqualTo(200);
        }
        assertThat(passed).hasValue(LIMIT * 6);
    }
}
