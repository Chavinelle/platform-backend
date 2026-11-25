package platform.dto.response;

import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.StageKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Indicateurs de recrutement d'une entreprise sur une période (9.1, 9.2).
 * Les candidatures comptées sont celles <b>reçues</b> sur la période ; les embauches (délai d'embauche)
 * sont celles <b>prononcées</b> sur la période.
 */
public record RecruitmentStats(
        Period period, Totals totals, List<StatusCount> byStatus, List<SourceCount> bySource,
        List<JobCount> byJob, List<StageCount> byStage, List<Bucket> timeline,
        TimeToHire timeToHire, List<ConversionStep> conversion) {

    /** {@code granularity} : DAY, WEEK ou MONTH, choisie selon la durée de la période. */
    public record Period(LocalDate from, LocalDate to, String granularity, Long jobId, String jobTitle) {}

    public record Totals(long applications, long inProgress, long hired, long rejected, long withdrawn,
                         long publishedJobs) {}

    public record StatusCount(ApplicationStatus status, long count) {}

    public record SourceCount(ApplicationSource source, long count) {}

    public record JobCount(Long jobId, String title, long applications, long hired) {}

    /**
     * Une offre choisie : chaque étape de son pipeline, avec les candidatures qui s'y trouvent ({@code current})
     * et celles qui l'ont atteinte à un moment ({@code reached}) ; vide sans offre choisie.
     */
    public record StageCount(Long stageId, String name, StageKind kind, long current, long reached) {}

    /** {@code start} : premier jour de la tranche (jour, lundi de la semaine ou 1er du mois). */
    public record Bucket(LocalDate start, long applications) {}

    /** Délai entre la candidature et l'embauche, en jours (null sans embauche sur la période). */
    public record TimeToHire(long hires, BigDecimal averageDays, BigDecimal medianDays, Long minDays, Long maxDays) {}

    /** Étape de l'entonnoir ; {@code rate} : part des candidatures reçues (en %), {@code fromPrevious} : depuis l'étape précédente. */
    public record ConversionStep(String key, String label, long count, BigDecimal rate, BigDecimal fromPrevious) {}
}
