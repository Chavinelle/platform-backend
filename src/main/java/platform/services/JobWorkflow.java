package platform.services;

import platform.enums.JobStatus;

import java.util.Map;
import java.util.Set;

import static platform.enums.JobStatus.*;

public final class JobWorkflow {

    private static final Map<JobStatus, Set<JobStatus>> ALLOWED = Map.of(
            BROUILLON, Set.of(EN_ATTENTE_VALIDATION, PUBLIEE, ARCHIVEE),
            EN_ATTENTE_VALIDATION, Set.of(PUBLIEE, BROUILLON),
            PUBLIEE, Set.of(SUSPENDUE, CLOTUREE, POURVUE),
            SUSPENDUE, Set.of(PUBLIEE, CLOTUREE),
            CLOTUREE, Set.of(PUBLIEE, ARCHIVEE),
            POURVUE, Set.of(ARCHIVEE),
            ARCHIVEE, Set.of());

    private JobWorkflow() {}

    public static Set<JobStatus> next(JobStatus status) {
        return ALLOWED.getOrDefault(status, Set.of());
    }

    public static boolean canMove(JobStatus from, JobStatus to) {
        return next(from).contains(to);
    }

    public static boolean isEditable(JobStatus status) {
        return status == BROUILLON || status == EN_ATTENTE_VALIDATION
                || status == PUBLIEE || status == SUSPENDUE;
    }
}