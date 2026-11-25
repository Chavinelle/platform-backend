package platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Limite de débit sur les routes d'authentification (11.1) : connexion, inscription, codes de vérification,
 * mot de passe oublié. Fenêtre fixe d'une minute par adresse IP et par route ; au-delà : 429.
 * Complète le verrouillage d'un compte après plusieurs mots de passe erronés (qui ne protège qu'un compte à la fois).
 * En mémoire : suffisant pour une instance ; plusieurs instances demanderaient un stockage partagé.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED = 10_000;

    private final int limitPerMinute;
    private final LongSupplier clockMillis;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired   // constructeur utilisé par Spring (deux constructeurs)
    public AuthRateLimitFilter(@Value("${platform.security.auth-rate-limit-per-minute:20}") int limitPerMinute) {
        this(limitPerMinute, System::currentTimeMillis);
    }

    /** Horloge remplaçable : les tests unitaires simulent le passage d'une minute. */
    AuthRateLimitFilter(int limitPerMinute, LongSupplier clockMillis) {
        this.limitPerMinute = limitPerMinute;
        this.clockMillis = clockMillis;
    }

    private static final class Window {
        final long minute;
        int count;

        Window(long minute) {
            this.minute = minute;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !request.getServletPath().startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long nowMs = clockMillis.getAsLong();
        long minute = nowMs / 60_000;
        String key = request.getRemoteAddr() + "|" + request.getServletPath();
        if (windows.size() > MAX_TRACKED) windows.values().removeIf(w -> w.minute < minute);   // nettoyage des fenêtres passées
        Window w = windows.compute(key, (k, old) -> {
            Window next = old == null || old.minute != minute ? new Window(minute) : old;
            next.count++;
            return next;
        });
        if (w.count > limitPerMinute) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(60 - (nowMs / 1000) % 60));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now() + "\",\"status\":429,"
                    + "\"error\":\"Too Many Requests\",\"message\":\"Trop de tentatives : réessayez dans une minute.\","
                    + "\"path\":\"" + request.getRequestURI().replace("\"", "") + "\",\"fieldErrors\":null}");
            return;
        }
        chain.doFilter(request, response);
    }
}
