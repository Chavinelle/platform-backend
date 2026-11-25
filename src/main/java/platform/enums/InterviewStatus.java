package platform.enums;

import java.util.EnumSet;
import java.util.Set;

/** Proposé, confirmé, reporté, réalisé, annulé, absent (cahier des charges, 4.2). */
public enum InterviewStatus {
    PROPOSE, CONFIRME, REPORTE, REALISE, ANNULE, ABSENT;

    /** Entretiens qui occupent encore le créneau : pris en compte pour les conflits (RG9) et les rappels. */
    public static final Set<InterviewStatus> ACTIVE = EnumSet.of(PROPOSE, CONFIRME, REPORTE);

    public boolean isActive() {
        return ACTIVE.contains(this);
    }
}
