package platform.configs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
public class AppClock {

    private final ZoneId zone;

    public AppClock(@Value("${platform.timezone:}") String timezone) {
        this.zone = timezone == null || timezone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(timezone);
    }

    public LocalDateTime now() {
        return LocalDateTime.now(zone);
    }

    /** Fuseau de l'entreprise : les dates des entretiens sont saisies et stockées dans ce fuseau. */
    public ZoneId zone() {
        return zone;
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }
}