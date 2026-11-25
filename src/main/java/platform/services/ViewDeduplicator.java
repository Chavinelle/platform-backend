package platform.services;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ViewDeduplicator {

    private static final Duration WINDOW = Duration.ofMinutes(30);
    private static final int PURGE_THRESHOLD = 50_000;

    private final Map<String, Instant> seen = new ConcurrentHashMap<>();

    /** Vrai si cette clé n'a pas été vue dans la fenêtre : la vue doit alors être comptée. */
    public boolean firstView(String key, Instant now) {
        if (seen.size() > PURGE_THRESHOLD) {
            seen.entrySet().removeIf(e -> !e.getValue().plus(WINDOW).isAfter(now));
        }
        boolean[] counted = {false};
        seen.compute(key, (k, last) -> {
            if (last == null || !last.plus(WINDOW).isAfter(now)) {
                counted[0] = true;
                return now;
            }
            return last;
        });
        return counted[0];
    }
}